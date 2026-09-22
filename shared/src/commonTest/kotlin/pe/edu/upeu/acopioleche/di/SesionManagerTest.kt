package pe.edu.upeu.acopioleche.di

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import pe.edu.upeu.acopioleche.data.fake.FakeTokenStorage
import pe.edu.upeu.acopioleche.data.fake.FakeUsuarioRepository
import pe.edu.upeu.acopioleche.data.remote.AuthTokenProvider
import pe.edu.upeu.acopioleche.data.remote.v1.AuthApiV1
import pe.edu.upeu.acopioleche.domain.model.RolUsuario
import pe.edu.upeu.acopioleche.domain.model.SesionActiva

class SesionManagerTest {

    private fun authApi(engine: MockEngine = MockEngine { respond("""{"message":"Sesión cerrada."}""", HttpStatusCode.OK) }): AuthApiV1 {
        val client = HttpClient(engine) {
            expectSuccess = false
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return AuthApiV1(client, baseUrl = { "http://test/api/v1" })
    }

    private val sesionDeEjemplo = SesionActiva(
        usuarioId = "A-01",
        nombreCompleto = "Juan Mamani",
        rol = RolUsuario.ACOPIADOR,
        centroAcopioId = "CA-002",
    )

    @Test
    fun `iniciarSesion guarda el token y abre la sesion activa`() = runBlocking {
        try {
            val tokenStorage = FakeTokenStorage()
            val manager = SesionManager(authApi(), tokenStorage, FakeUsuarioRepository())

            manager.iniciarSesion(sesion = sesionDeEjemplo, token = "tok-123")

            assertEquals(sesionDeEjemplo, SesionActivaHolder.sesion.value)
            assertEquals("tok-123", tokenStorage.leer()?.token)
            assertEquals("tok-123", AuthTokenProvider.token)
        } finally {
            SesionActivaHolder.cerrar()
            AuthTokenProvider.token = null
        }
    }

    @Test
    fun `restaurarSesionSiExiste reconstruye la sesion desde un token guardado`() = runBlocking {
        try {
            val tokenStorage = FakeTokenStorage()
            tokenStorage.guardar(usuarioId = "A-01", token = "tok-persistido")
            val manager = SesionManager(authApi(), tokenStorage, FakeUsuarioRepository())

            manager.restaurarSesionSiExiste()

            val sesion = SesionActivaHolder.sesion.value
            assertEquals("A-01", sesion?.usuarioId)
            assertEquals(RolUsuario.ACOPIADOR, sesion?.rol)
            assertEquals("tok-persistido", AuthTokenProvider.token)
        } finally {
            SesionActivaHolder.cerrar()
            AuthTokenProvider.token = null
        }
    }

    @Test
    fun `restaurarSesionSiExiste no hace nada sin token guardado`() = runBlocking {
        try {
            val manager = SesionManager(authApi(), FakeTokenStorage(), FakeUsuarioRepository())

            manager.restaurarSesionSiExiste()

            assertNull(SesionActivaHolder.sesion.value)
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `cerrarSesion limpia el token local aunque el logout remoto falle sin conexion`() = runBlocking {
        try {
            val tokenStorage = FakeTokenStorage()
            val manager = SesionManager(authApi(MockEngine { throw RuntimeException("sin señal") }), tokenStorage, FakeUsuarioRepository())
            manager.iniciarSesion(sesion = sesionDeEjemplo, token = "tok-123")

            manager.cerrarSesion()

            assertNull(SesionActivaHolder.sesion.value)
            assertNull(tokenStorage.leer())
            assertNull(AuthTokenProvider.token)
        } finally {
            SesionActivaHolder.cerrar()
            AuthTokenProvider.token = null
        }
    }

    @Test
    fun `cerrarPorTokenInvalido limpia la sesion local sin llamar al servidor`() = runBlocking {
        try {
            val tokenStorage = FakeTokenStorage()
            val manager = SesionManager(authApi(MockEngine { error("no debería llamarse al servidor") }), tokenStorage, FakeUsuarioRepository())
            manager.iniciarSesion(sesion = sesionDeEjemplo, token = "tok-123")

            manager.cerrarPorTokenInvalido()

            assertNull(SesionActivaHolder.sesion.value)
            assertNull(tokenStorage.leer())
        } finally {
            SesionActivaHolder.cerrar()
            AuthTokenProvider.token = null
        }
    }
}
