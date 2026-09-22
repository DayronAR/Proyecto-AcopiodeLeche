package pe.edu.upeu.acopioleche.presentation.login

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pe.edu.upeu.acopioleche.data.remote.v1.AuthApiV1
import pe.edu.upeu.acopioleche.data.remote.v1.ErrorRed
import pe.edu.upeu.acopioleche.data.remote.v1.ResultadoRed
import pe.edu.upeu.acopioleche.data.remote.v1.mapper.aSesionActiva
import pe.edu.upeu.acopioleche.data.sync.BajadaSyncManager
import pe.edu.upeu.acopioleche.di.SesionManager
import pe.edu.upeu.acopioleche.domain.model.EstadoBloqueoCuenta
import pe.edu.upeu.acopioleche.domain.model.ResultadoLogin
import pe.edu.upeu.acopioleche.domain.model.RolUsuario
import pe.edu.upeu.acopioleche.domain.model.SesionActiva
import pe.edu.upeu.acopioleche.domain.model.Usuario
import pe.edu.upeu.acopioleche.domain.repository.UsuarioRepository
import pe.edu.upeu.acopioleche.domain.service.PasswordHasher
import pe.edu.upeu.acopioleche.domain.service.PoliticaBloqueoLogin
import pe.edu.upeu.acopioleche.domain.service.ReglasNegocio
import pe.edu.upeu.acopioleche.presentation.core.AppViewModel

/**
 * Login remoto-primero con respaldo local sin conexión (Fase 2, `docs/api-contrato.md`):
 *   1. Siempre intenta `POST /auth/login` primero.
 *   2. Éxito: cachea localmente (hash de la contraseña recién validada, para poder verificarla
 *      sin conexión después) y abre la sesión con el token nuevo — ver [SesionManager].
 *   3. [ErrorRed.SinConexion]: solo permite entrar sin internet a un usuario que YA inició
 *      sesión con éxito antes en este dispositivo ([Usuario.autenticadoRemotamente]), verificando
 *      la contraseña contra el hash cacheado con la misma [PoliticaBloqueoLogin] de siempre.
 *      Cualquier otro usuario (o el mismo, si nunca se autenticó remotamente acá) recibe
 *      [ResultadoLogin.RequiereConexion].
 *   4. 401/422/5xx/429 del servidor: nunca se cae al respaldo local — esos son respuestas reales
 *      del servidor, no ausencia de red.
 */
class LoginViewModel(
    scope: CoroutineScope,
    private val usuarioRepository: UsuarioRepository,
    private val reglasNegocio: ReglasNegocio,
    private val authApi: AuthApiV1,
    private val sesionManager: SesionManager,
    private val bajadaSyncManager: BajadaSyncManager,
    private val dispositivo: String,
) : AppViewModel(scope = scope) {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onNombreUsuarioChange(valor: String) {
        _uiState.value = _uiState.value.copy(nombreUsuario = valor, mensajeError = null)
    }

    fun onContrasenaChange(valor: String) {
        _uiState.value = _uiState.value.copy(contrasena = valor, mensajeError = null)
    }

    fun onIngresarClick() {
        val estado = _uiState.value
        if (estado.nombreUsuario.isBlank() || estado.contrasena.isBlank()) {
            _uiState.value = estado.copy(mensajeError = "Ingresa usuario y contraseña")
            return
        }
        scope.launch {
            _uiState.value = _uiState.value.copy(validando = true, mensajeError = null)
            val resultado = autenticar(
                nombreUsuario = estado.nombreUsuario,
                contrasenaPlano = estado.contrasena,
                ahora = Clock.System.now(),
            )
            _uiState.value = when (resultado) {
                is ResultadoLogin.Exitoso -> {
                    sincronizarBajadaSiCorresponde(resultado.sesion.rol)
                    _uiState.value.copy(validando = false, sesionIniciada = resultado.sesion)
                }
                is ResultadoLogin.CredencialesInvalidas ->
                    _uiState.value.copy(validando = false, mensajeError = "Usuario o contraseña incorrectos")
                is ResultadoLogin.CuentaBloqueada ->
                    _uiState.value.copy(
                        validando = false,
                        mensajeError = "Cuenta bloqueada por intentos fallidos. Espere ${resultado.minutosRestantes} minutos e inténtelo de nuevo.",
                    )
                is ResultadoLogin.RequiereConexion ->
                    _uiState.value.copy(
                        validando = false,
                        mensajeError = "Se requiere conexión a internet para el primer inicio de sesión en este dispositivo.",
                    )
                is ResultadoLogin.ErrorDeRed ->
                    _uiState.value.copy(validando = false, mensajeError = resultado.mensaje)
            }
        }
    }

    private suspend fun autenticar(nombreUsuario: String, contrasenaPlano: String, ahora: Instant): ResultadoLogin =
        when (val remoto = authApi.login(usuario = nombreUsuario, contrasena = contrasenaPlano, dispositivo = dispositivo)) {
            is ResultadoRed.Exito -> {
                val dto = remoto.datos
                val sesion = dto.usuario.aSesionActiva()
                usuarioRepository.guardarUsuarioRemoto(
                    Usuario(
                        id = dto.usuario.id,
                        nombreUsuario = dto.usuario.nombreUsuario,
                        contrasena = PasswordHasher.hash(contrasenaPlano = contrasenaPlano),
                        rol = sesion.rol,
                        nombreCompleto = dto.usuario.nombreCompleto,
                        centroAcopioId = sesion.centroAcopioId,
                        proveedorId = sesion.proveedorId,
                        autenticadoRemotamente = true,
                    ),
                )
                sesionManager.iniciarSesion(sesion = sesion, token = dto.token)
                ResultadoLogin.Exitoso(sesion = sesion)
            }
            is ResultadoRed.Fallo -> when (val error = remoto.error) {
                ErrorRed.SinConexion -> autenticarSinConexion(nombreUsuario, contrasenaPlano, ahora)
                ErrorRed.NoAutenticado -> ResultadoLogin.CredencialesInvalidas
                is ErrorRed.CuentaBloqueada -> ResultadoLogin.CuentaBloqueada(minutosRestantes = error.minutosRestantes)
                is ErrorRed.SinPermiso -> ResultadoLogin.ErrorDeRed(mensaje = error.mensaje)
                is ErrorRed.DatosInvalidos -> ResultadoLogin.ErrorDeRed(mensaje = error.mensaje)
                is ErrorRed.ErrorServidor -> ResultadoLogin.ErrorDeRed(mensaje = error.mensaje)
            }
        }

    private suspend fun autenticarSinConexion(nombreUsuario: String, contrasenaPlano: String, ahora: Instant): ResultadoLogin {
        val usuario = usuarioRepository.buscarPorNombreUsuario(nombreUsuario = nombreUsuario)
            ?.takeIf { it.autenticadoRemotamente }
            ?: return ResultadoLogin.RequiereConexion

        when (val bloqueo = PoliticaBloqueoLogin.evaluar(usuario.intentosFallidos, usuario.ultimoIntentoFallidoEn, ahora, reglasNegocio)) {
            is EstadoBloqueoCuenta.Bloqueado -> return ResultadoLogin.CuentaBloqueada(minutosRestantes = bloqueo.minutosRestantes)
            is EstadoBloqueoCuenta.Habilitado -> {
                if (usuario.intentosFallidos >= reglasNegocio.maxIntentosFallidos) {
                    usuarioRepository.reiniciarIntentos(usuarioId = usuario.id)
                }
            }
        }

        val credencialesValidas = PasswordHasher.verificar(contrasenaPlano = contrasenaPlano, contra = usuario.contrasena)
        if (!credencialesValidas) {
            usuarioRepository.registrarIntentoFallido(usuarioId = usuario.id, momento = ahora)
            val nuevosIntentos = usuario.intentosFallidos + 1
            val bloqueoTrasFallo = PoliticaBloqueoLogin.evaluar(nuevosIntentos, ahora, ahora, reglasNegocio)
            if (bloqueoTrasFallo is EstadoBloqueoCuenta.Bloqueado) {
                return ResultadoLogin.CuentaBloqueada(minutosRestantes = bloqueoTrasFallo.minutosRestantes)
            }
            return ResultadoLogin.CredencialesInvalidas
        }

        usuarioRepository.registrarLoginExitoso(usuarioId = usuario.id)
        val sesion = SesionActiva(
            usuarioId = usuario.id,
            nombreCompleto = usuario.nombreCompleto,
            rol = usuario.rol,
            centroAcopioId = usuario.centroAcopioId,
            proveedorId = usuario.proveedorId,
        )
        sesionManager.iniciarSesionOffline(sesion = sesion)
        return ResultadoLogin.Exitoso(sesion = sesion)
    }

    /**
     * FASE 3 (`docs/api-contrato.md`): bajada al iniciar sesión, además de la periódica por
     * WorkManager. Solo `ACOPIADOR` — cualquier otro rol recibe 403 en este endpoint, así que
     * intentarlo para los demás sería una llamada garantizada a fallar. Best-effort: si no hay
     * red, [BajadaSyncManager.sincronizar] ya reporta el error sin lanzar excepción, y el próximo
     * ciclo periódico lo reintenta.
     */
    private fun sincronizarBajadaSiCorresponde(rol: RolUsuario) {
        if (rol != RolUsuario.ACOPIADOR) return
        scope.launch { bajadaSyncManager.sincronizar() }
    }
}
