package pe.edu.upeu.acopioleche.presentation.login

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import pe.edu.upeu.acopioleche.data.fake.FakeCentroAcopioRepository
import pe.edu.upeu.acopioleche.data.fake.FakeEstadoSincronizacionRepository
import pe.edu.upeu.acopioleche.data.fake.FakePrecioTemporadaRepository
import pe.edu.upeu.acopioleche.data.fake.FakeProveedorRepository
import pe.edu.upeu.acopioleche.data.fake.FakeRangoCalidadRepository
import pe.edu.upeu.acopioleche.data.fake.FakeRutaRepository
import pe.edu.upeu.acopioleche.data.fake.FakeTokenStorage
import pe.edu.upeu.acopioleche.data.fake.FakeUsuarioRepository
import pe.edu.upeu.acopioleche.data.remote.v1.AuthApiV1
import pe.edu.upeu.acopioleche.data.remote.v1.SyncApiV1
import pe.edu.upeu.acopioleche.data.sync.BajadaSyncManager
import pe.edu.upeu.acopioleche.di.SesionActivaHolder
import pe.edu.upeu.acopioleche.di.SesionManager
import pe.edu.upeu.acopioleche.domain.model.RolUsuario
import pe.edu.upeu.acopioleche.domain.model.Usuario
import pe.edu.upeu.acopioleche.domain.service.PasswordHasher
import pe.edu.upeu.acopioleche.domain.service.ReglasNegocio

/**
 * Login remoto-primero con respaldo local sin conexión (Fase 2, ver [LoginViewModel]). No usa
 * `FakeUsuarioRepository.seed()` como fuente de verdad del login: esas cuentas demo tienen
 * `autenticadoRemotamente = false`, así que solo sirven para armar el escenario "usuario existe
 * localmente pero nunca inició sesión remota" en los tests de `RequiereConexion`.
 *
 * `onIngresarClick()` dispara `scope.launch { ... }` con una llamada HTTP real de Ktor de por
 * medio (contra `MockEngine`, que despacha en un dispatcher real, no el del test) — a diferencia
 * del `FakeUsuarioRepository` puro de antes, leer `uiState.value` justo después de
 * `onIngresarClick()` es una carrera. [esperarResultado] espera la emisión final del Flow
 * (`sesionIniciada` o `mensajeError` distinto de null) en vez de asumir que ya terminó.
 */
class LoginViewModelTest {

    private suspend fun LoginViewModel.esperarResultado(): LoginUiState =
        uiState.first { it.sesionIniciada != null || it.mensajeError != null }

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

    private fun clienteMock(engine: MockEngine): HttpClient =
        HttpClient(engine) {
            expectSuccess = false
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }

    private fun loginJson(
        id: String = "SRV-A-01",
        nombreUsuario: String = "jacopiador1",
        nombreCompleto: String = "Juan Pérez Quispe",
        rol: String = "ACOPIADOR",
        acopiadorId: String? = "ACOP-01",
        centroAcopioId: String? = "CA-002",
        proveedorId: String? = null,
        token: String = "1|tok-de-prueba",
    ): String =
        """
        {
          "token": "$token",
          "token_type": "Bearer",
          "usuario": {
            "id": "$id",
            "nombre_usuario": "$nombreUsuario",
            "nombre_completo": "$nombreCompleto",
            "rol": "$rol",
            "acopiador_id": ${acopiadorId?.let { "\"$it\"" }},
            "centro_acopio_id": ${centroAcopioId?.let { "\"$it\"" }},
            "proveedor_id": ${proveedorId?.let { "\"$it\"" }}
          }
        }
        """.trimIndent()

    private fun crearViewModel(
        engine: MockEngine,
        usuarioRepository: FakeUsuarioRepository = FakeUsuarioRepository(),
        tokenStorage: FakeTokenStorage = FakeTokenStorage(),
    ): Pair<LoginViewModel, FakeUsuarioRepository> {
        val authApi = AuthApiV1(clienteMock(engine), baseUrl = { "http://test/api/v1" })
        val sesionManager = SesionManager(authApi, tokenStorage, usuarioRepository)
        val viewModel = LoginViewModel(
            scope = CoroutineScope(Dispatchers.Unconfined),
            usuarioRepository = usuarioRepository,
            reglasNegocio = ReglasNegocio(),
            authApi = authApi,
            sesionManager = sesionManager,
            bajadaSyncManager = bajadaSyncManagerDePrueba(sesionManager),
            dispositivo = "test-device",
        )
        return viewModel to usuarioRepository
    }

    /**
     * El login exitoso de un ACOPIADOR dispara una bajada en segundo plano (ver
     * [LoginViewModel.sincronizarBajadaSiCorresponde]). No es lo que prueban estos tests — solo
     * necesita no reventar; su MockEngine simula "sin señal", que [BajadaSyncManager.sincronizar]
     * ya sabe reportar como error sin lanzar excepción.
     */
    private fun bajadaSyncManagerDePrueba(sesionManager: SesionManager): BajadaSyncManager {
        val client = clienteMock(MockEngine { throw RuntimeException("sin señal") })
        return BajadaSyncManager(
            syncApi = SyncApiV1(client, baseUrl = { "http://test/api/v1" }),
            rutaRepository = FakeRutaRepository(),
            proveedorRepository = FakeProveedorRepository(),
            centroAcopioRepository = FakeCentroAcopioRepository(),
            precioTemporadaRepository = FakePrecioTemporadaRepository(),
            rangoCalidadRepository = FakeRangoCalidadRepository(),
            estadoSincronizacionRepository = FakeEstadoSincronizacionRepository(),
            sesionManager = sesionManager,
        )
    }

    @Test
    fun `login remoto exitoso para ACOPIADOR inicia sesion y cachea el usuario localmente`() = runBlocking {
        try {
            val (viewModel, repo) = crearViewModel(MockEngine { respond(loginJson(), HttpStatusCode.OK, jsonHeaders()) })

            viewModel.onNombreUsuarioChange("jacopiador1")
            viewModel.onContrasenaChange("clave-secreta")
            viewModel.onIngresarClick()
            val estado = viewModel.esperarResultado()

            val sesion = estado.sesionIniciada
            assertNotNull(sesion)
            assertEquals("SRV-A-01", sesion.usuarioId)
            assertEquals(RolUsuario.ACOPIADOR, sesion.rol)
            assertEquals("CA-002", sesion.centroAcopioId)
            assertEquals(sesion, SesionActivaHolder.sesion.value)

            val cacheado = repo.buscarPorId("SRV-A-01")
            assertNotNull(cacheado)
            assertEquals(true, cacheado.autenticadoRemotamente)
            assertEquals(true, PasswordHasher.verificar("clave-secreta", cacheado.contrasena))
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `login remoto exitoso para ADMINISTRADOR no trae centro ni proveedor`() = runBlocking {
        try {
            val (viewModel, _) = crearViewModel(
                MockEngine {
                    respond(
                        loginJson(id = "SRV-ADM-01", nombreUsuario = "admin", rol = "ADMINISTRADOR", acopiadorId = null, centroAcopioId = null),
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                },
            )

            viewModel.onNombreUsuarioChange("admin")
            viewModel.onContrasenaChange("Admin2026")
            viewModel.onIngresarClick()
            val estado = viewModel.esperarResultado()

            val sesion = estado.sesionIniciada
            assertNotNull(sesion)
            assertEquals(RolUsuario.ADMINISTRADOR, sesion.rol)
            assertNull(sesion.centroAcopioId)
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `login remoto exitoso cubre los 5 roles`() = runBlocking {
        try {
            data class Caso(val rol: RolUsuario, val centroAcopioId: String?, val proveedorId: String?)
            val casos = listOf(
                Caso(RolUsuario.ACOPIADOR, "CA-002", null),
                Caso(RolUsuario.ADMINISTRADOR, null, null),
                Caso(RolUsuario.ENCARGADO_PAGOS, null, null),
                Caso(RolUsuario.PRODUCTOR_LACTEOS, null, null),
                Caso(RolUsuario.PRODUCTOR, null, "P-014"),
            )
            casos.forEach { caso ->
                val (viewModel, _) = crearViewModel(
                    MockEngine {
                        respond(
                            loginJson(
                                id = "SRV-${caso.rol}",
                                rol = caso.rol.name,
                                acopiadorId = if (caso.rol == RolUsuario.ACOPIADOR) "ACOP-01" else null,
                                centroAcopioId = caso.centroAcopioId,
                                proveedorId = caso.proveedorId,
                            ),
                            HttpStatusCode.OK,
                            jsonHeaders(),
                        )
                    },
                )
                viewModel.onNombreUsuarioChange("usuario-${caso.rol}")
                viewModel.onContrasenaChange("clave")
                viewModel.onIngresarClick()
                val estado = viewModel.esperarResultado()

                val sesion = estado.sesionIniciada
                assertNotNull(sesion, "rol ${caso.rol} debería iniciar sesión")
                assertEquals(caso.rol, sesion.rol)
                assertEquals(caso.centroAcopioId, sesion.centroAcopioId)
                assertEquals(caso.proveedorId, sesion.proveedorId)
                SesionActivaHolder.cerrar()
            }
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `401 remoto muestra credenciales invalidas y no cachea nada localmente`() = runBlocking {
        try {
            val (viewModel, repo) = crearViewModel(
                MockEngine { respond("""{"message":"Usuario o contraseña incorrectos."}""", HttpStatusCode.Unauthorized, jsonHeaders()) },
            )

            viewModel.onNombreUsuarioChange("jacopiador1")
            viewModel.onContrasenaChange("mal-tipeada")
            viewModel.onIngresarClick()
            val estado = viewModel.esperarResultado()

            assertEquals("Usuario o contraseña incorrectos", estado.mensajeError)
            assertNull(estado.sesionIniciada)
            assertNull(repo.buscarPorNombreUsuario("jacopiador1"))
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `423 remoto muestra cuenta bloqueada con los minutos del servidor`() = runBlocking {
        try {
            val (viewModel, _) = crearViewModel(
                MockEngine {
                    respond(
                        """{"message":"Cuenta bloqueada.","minutos_restantes":8}""",
                        HttpStatusCode(423, "Locked"),
                        jsonHeaders(),
                    )
                },
            )

            viewModel.onNombreUsuarioChange("jacopiador1")
            viewModel.onContrasenaChange("clave-secreta")
            viewModel.onIngresarClick()
            val estado = viewModel.esperarResultado()

            assertEquals(
                "Cuenta bloqueada por intentos fallidos. Espere 8 minutos e inténtelo de nuevo.",
                estado.mensajeError,
            )
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `sin conexion y sin sesion previa en el dispositivo exige conexion a internet`() = runBlocking {
        try {
            val (viewModel, _) = crearViewModel(MockEngine { throw RuntimeException("sin señal") })

            viewModel.onNombreUsuarioChange("nuncaAntes")
            viewModel.onContrasenaChange("cualquiera")
            viewModel.onIngresarClick()
            val estado = viewModel.esperarResultado()

            assertEquals(
                "Se requiere conexión a internet para el primer inicio de sesión en este dispositivo.",
                estado.mensajeError,
            )
            assertNull(estado.sesionIniciada)
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `sin conexion pero con sesion previa cacheada permite entrar con la contrasena correcta`() = runBlocking {
        try {
            val repo = FakeUsuarioRepository()
            repo.guardarUsuarioRemoto(
                Usuario(
                    id = "SRV-A-01",
                    nombreUsuario = "jacopiador1",
                    contrasena = PasswordHasher.hash("clave-secreta"),
                    rol = RolUsuario.ACOPIADOR,
                    nombreCompleto = "Juan Pérez Quispe",
                    centroAcopioId = "CA-002",
                    autenticadoRemotamente = true,
                ),
            )
            val (viewModel, _) = crearViewModel(MockEngine { throw RuntimeException("sin señal") }, usuarioRepository = repo)

            viewModel.onNombreUsuarioChange("jacopiador1")
            viewModel.onContrasenaChange("clave-secreta")
            viewModel.onIngresarClick()
            val estado = viewModel.esperarResultado()

            val sesion = estado.sesionIniciada
            assertNotNull(sesion)
            assertEquals("SRV-A-01", sesion.usuarioId)
            assertEquals(sesion, SesionActivaHolder.sesion.value)
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `sin conexion con contrasena incorrecta contra el hash cacheado muestra credenciales invalidas`() = runBlocking {
        try {
            val repo = FakeUsuarioRepository()
            repo.guardarUsuarioRemoto(
                Usuario(
                    id = "SRV-A-01",
                    nombreUsuario = "jacopiador1",
                    contrasena = PasswordHasher.hash("clave-secreta"),
                    rol = RolUsuario.ACOPIADOR,
                    nombreCompleto = "Juan Pérez Quispe",
                    centroAcopioId = "CA-002",
                    autenticadoRemotamente = true,
                ),
            )
            val (viewModel, _) = crearViewModel(MockEngine { throw RuntimeException("sin señal") }, usuarioRepository = repo)

            viewModel.onNombreUsuarioChange("jacopiador1")
            viewModel.onContrasenaChange("incorrecta")
            viewModel.onIngresarClick()
            val estado = viewModel.esperarResultado()

            assertEquals("Usuario o contraseña incorrectos", estado.mensajeError)
            assertNull(estado.sesionIniciada)
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `sin conexion 3 intentos fallidos consecutivos bloquean la cuenta localmente por 10 minutos`() = runBlocking {
        try {
            val repo = FakeUsuarioRepository()
            repo.guardarUsuarioRemoto(
                Usuario(
                    id = "SRV-A-01",
                    nombreUsuario = "jacopiador1",
                    contrasena = PasswordHasher.hash("clave-secreta"),
                    rol = RolUsuario.ACOPIADOR,
                    nombreCompleto = "Juan Pérez Quispe",
                    centroAcopioId = "CA-002",
                    autenticadoRemotamente = true,
                ),
            )
            val (viewModel, _) = crearViewModel(MockEngine { throw RuntimeException("sin señal") }, usuarioRepository = repo)

            var estado: LoginUiState = viewModel.uiState.value
            repeat(3) {
                viewModel.onNombreUsuarioChange("jacopiador1")
                viewModel.onContrasenaChange("mala-clave")
                viewModel.onIngresarClick()
                estado = viewModel.esperarResultado()
            }

            assertEquals(
                "Cuenta bloqueada por intentos fallidos. Espere 10 minutos e inténtelo de nuevo.",
                estado.mensajeError,
            )
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `usuario local sin autenticacion remota previa no puede entrar sin conexion`() = runBlocking {
        try {
            val (viewModel, _) = crearViewModel(MockEngine { throw RuntimeException("sin señal") })
            // FakeUsuarioRepository.seed() trae "jmamani" con autenticadoRemotamente = false.

            viewModel.onNombreUsuarioChange("jmamani")
            viewModel.onContrasenaChange("Acopio2026")
            viewModel.onIngresarClick()
            val estado = viewModel.esperarResultado()

            assertEquals(
                "Se requiere conexión a internet para el primer inicio de sesión en este dispositivo.",
                estado.mensajeError,
            )
        } finally {
            SesionActivaHolder.cerrar()
        }
    }
}
