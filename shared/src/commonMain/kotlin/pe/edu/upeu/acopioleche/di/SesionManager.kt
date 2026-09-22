package pe.edu.upeu.acopioleche.di

import pe.edu.upeu.acopioleche.data.auth.TokenStorage
import pe.edu.upeu.acopioleche.data.remote.AuthTokenProvider
import pe.edu.upeu.acopioleche.data.remote.v1.AuthApiV1
import pe.edu.upeu.acopioleche.domain.model.SesionActiva
import pe.edu.upeu.acopioleche.domain.repository.UsuarioRepository

/**
 * Único punto que escribe en [SesionActivaHolder] + [TokenStorage] + el token compartido del
 * `HttpClient` ([AuthTokenProvider]), para que "iniciar sesión", "cerrar sesión" y
 * "el servidor invalidó el token" (401 en cualquier llamada autenticada, Fase 2) queden
 * consistentes sin duplicar esta lógica entre [pe.edu.upeu.acopioleche.presentation.login.LoginViewModel]
 * y [pe.edu.upeu.acopioleche.data.sync.BajadaSyncManager].
 */
class SesionManager(
    private val authApi: AuthApiV1,
    private val tokenStorage: TokenStorage,
    private val usuarioRepository: UsuarioRepository,
) {
    suspend fun iniciarSesion(sesion: SesionActiva, token: String) {
        tokenStorage.guardar(usuarioId = sesion.usuarioId, token = token)
        AuthTokenProvider.token = token
        SesionActivaHolder.iniciar(sesion = sesion)
    }

    /** Se llama una vez al arrancar la app: repone la sesión si el proceso murió con una activa. */
    suspend fun restaurarSesionSiExiste() {
        val guardada = tokenStorage.leer() ?: return
        val usuario = usuarioRepository.buscarPorId(guardada.usuarioId) ?: return
        AuthTokenProvider.token = guardada.token
        SesionActivaHolder.iniciar(
            sesion = SesionActiva(
                usuarioId = usuario.id,
                nombreCompleto = usuario.nombreCompleto,
                rol = usuario.rol,
                centroAcopioId = usuario.centroAcopioId,
                proveedorId = usuario.proveedorId,
            ),
        )
    }

    /**
     * Login sin conexión de un usuario ya cacheado (ver [Usuario.autenticadoRemotamente]): no hay
     * token nuevo que pedir, así que [TokenStorage] queda como estaba — el que ya tenía guardado
     * (válido o no; una petición autenticada real lo confirmará en cuanto vuelva la señal).
     */
    fun iniciarSesionOffline(sesion: SesionActiva) {
        SesionActivaHolder.iniciar(sesion = sesion)
    }

    /** Logout explícito (PerfilScreen): revoca el token en el servidor, best-effort — si no hay
     * conexión, igual cierra la sesión local (RN-07 no puede depender de tener internet). */
    suspend fun cerrarSesion() {
        tokenStorage.leer()?.let { guardada -> authApi.logout(guardada.token) }
        cerrarLocal()
    }

    /** 401 con un token guardado (Fase 2): el servidor ya lo invalidó, no hace falta avisarle. */
    fun cerrarPorTokenInvalido() {
        cerrarLocal()
    }

    private fun cerrarLocal() {
        tokenStorage.limpiar()
        AuthTokenProvider.token = null
        SesionActivaHolder.cerrar()
    }
}
