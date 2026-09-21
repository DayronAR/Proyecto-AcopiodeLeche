package pe.edu.upeu.acopioleche.data.sync

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import pe.edu.upeu.acopioleche.data.remote.api.EntregaApi
import pe.edu.upeu.acopioleche.domain.model.Entrega
import pe.edu.upeu.acopioleche.domain.model.EstadoEntrega
import pe.edu.upeu.acopioleche.domain.model.Turno
import pe.edu.upeu.acopioleche.domain.repository.EntregaRepository

/**
 * Caracteriza [EntregaSyncManager] contra un backend simulado con Ktor `MockEngine`: éxito,
 * fallo de red, 5xx, un 4xx que NO bloquea al resto de la cola, el reenvío idempotente del mismo
 * id (PUT), y los dos casos TRANSITORIOS que sí bloquean el ciclo sin marcar error permanente:
 * 405 y 404 sin body de validación (ruta inexistente en el servidor desplegado).
 */
class EntregaSyncManagerTest {

    private fun entrega(id: String, estado: EstadoEntrega = EstadoEntrega.Pendiente) = Entrega(
        id = id,
        proveedorId = "P-014",
        acopiadorId = "A-01",
        centroAcopioId = "CA-002",
        fecha = LocalDate(2026, 9, 10),
        turno = Turno.MANANA,
        volumenLitros = 24.0,
        estado = estado,
        cantidadPorongos = 1,
    )

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

    private fun clienteMock(engine: MockEngine): HttpClient =
        HttpClient(engine) {
            expectSuccess = false
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true })
            }
        }

    private class RepositorioFake(pendientesIniciales: List<Entrega> = emptyList()) : EntregaRepository {
        val sincronizadas = mutableListOf<String>()
        val erroresMarcados = mutableListOf<Pair<String, String>>()
        val reintentosPedidos = mutableListOf<String>()
        private val pendientes = MutableStateFlow(pendientesIniciales)

        override fun observarEntregasDeHoy(): Flow<List<Entrega>> = MutableStateFlow(emptyList())
        override fun observarEntregasDe(proveedorId: String): Flow<List<Entrega>> = MutableStateFlow(emptyList())
        override fun observarTodasLasEntregas(): Flow<List<Entrega>> = MutableStateFlow(emptyList())
        override fun observarPendientesDeSincronizar(): Flow<List<Entrega>> = pendientes
        override fun observarVolumenUltimaSemana(): Flow<List<Double>> = MutableStateFlow(emptyList())
        override suspend fun registrar(entrega: Entrega) = Unit
        override suspend fun buscarPorId(id: String): Entrega? = null
        override suspend fun eliminar(id: String) = Unit
        override suspend fun marcarSincronizada(id: String) {
            sincronizadas += id
        }
        override suspend fun marcarErrorSincronizacion(id: String, motivo: String) {
            erroresMarcados += id to motivo
        }
        override suspend fun reintentarSincronizacion(id: String) {
            reintentosPedidos += id
        }
        override fun observarConErrorDeSincronizacion(): Flow<List<Pair<Entrega, String>>> = MutableStateFlow(emptyList())
    }

    @Test
    fun `exito marca sincronizada cada entrega enviada`() = runBlocking {
        val repo = RepositorioFake(pendientesIniciales = listOf(entrega("ENT-1"), entrega("ENT-2")))
        val peticiones = mutableListOf<String>()
        val client = clienteMock(
            MockEngine { request ->
                peticiones += "${request.method.value} ${request.url.encodedPath}"
                assertEquals(HttpMethod.Put, request.method)
                respond("", HttpStatusCode.OK)
            },
        )
        val manager = EntregaSyncManager(repo, EntregaApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertEquals(2, resultado.enviados)
        assertEquals(null, resultado.error)
        assertEquals(listOf("ENT-1", "ENT-2"), repo.sincronizadas)
        assertEquals(listOf("PUT /api/entregas/ENT-1", "PUT /api/entregas/ENT-2"), peticiones)
    }

    @Test
    fun `reenviar el mismo id es idempotente por diseno (PUT), el manager no distingue reintento de envio nuevo`() = runBlocking {
        val repo = RepositorioFake(pendientesIniciales = listOf(entrega("ENT-1")))
        var vecesRecibida = 0
        val client = clienteMock(
            MockEngine { request ->
                vecesRecibida++
                assertEquals("/api/entregas/ENT-1", request.url.encodedPath)
                respond("", HttpStatusCode.OK)
            },
        )
        val manager = EntregaSyncManager(repo, EntregaApi(client, baseUrl = { "http://test/api" }))

        manager.sincronizar()
        manager.sincronizar()

        assertEquals(2, vecesRecibida)
        assertEquals(listOf("ENT-1", "ENT-1"), repo.sincronizadas)
    }

    @Test
    fun `un fallo de red corta el ciclo, reporta error y no pierde lo ya enviado antes del fallo`() = runBlocking {
        val repo = RepositorioFake(pendientesIniciales = listOf(entrega("ENT-1"), entrega("ENT-2")))
        val client = clienteMock(
            MockEngine { request ->
                if (request.url.encodedPath.endsWith("ENT-1")) {
                    respond("", HttpStatusCode.OK)
                } else {
                    throw RuntimeException("Sin conexión con el servidor")
                }
            },
        )
        val manager = EntregaSyncManager(repo, EntregaApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(1, resultado.enviados)
        assertEquals(listOf("ENT-1"), repo.sincronizadas)
        assertTrue(repo.erroresMarcados.isEmpty())
    }

    @Test
    fun `un 500 del servidor corta el ciclo igual que un fallo de red`() = runBlocking {
        val repo = RepositorioFake(pendientesIniciales = listOf(entrega("ENT-1")))
        val client = clienteMock(MockEngine { respond("Internal Server Error", HttpStatusCode.InternalServerError) })
        val manager = EntregaSyncManager(repo, EntregaApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(0, resultado.enviados)
        assertTrue(repo.erroresMarcados.isEmpty())
    }

    @Test
    fun `un 422 marca ESA entrega con error y el ciclo continua con las demas`() = runBlocking {
        val repo = RepositorioFake(pendientesIniciales = listOf(entrega("ENT-1"), entrega("ENT-2"), entrega("ENT-3")))
        val client = clienteMock(
            MockEngine { request ->
                if (request.url.encodedPath.endsWith("ENT-2")) {
                    respond(
                        """{"message":"El centro de acopio no existe","errors":{"centro_acopio_id":["inválido"]}}""",
                        HttpStatusCode.UnprocessableEntity,
                        jsonHeaders(),
                    )
                } else {
                    respond("", HttpStatusCode.OK)
                }
            },
        )
        val manager = EntregaSyncManager(repo, EntregaApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertEquals(null, resultado.error)
        assertEquals(2, resultado.enviados)
        assertEquals(listOf("ENT-1", "ENT-3"), repo.sincronizadas)
        assertEquals(1, repo.erroresMarcados.size)
        assertEquals("ENT-2", repo.erroresMarcados.single().first)
        assertEquals("El centro de acopio no existe", repo.erroresMarcados.single().second)
    }

    @Test
    fun `un 404 sin body de validacion corta el ciclo, no marca error permanente (ruta inexistente en el servidor)`() = runBlocking {
        val repo = RepositorioFake(pendientesIniciales = listOf(entrega("ENT-1"), entrega("ENT-2")))
        val client = clienteMock(
            MockEngine { request ->
                if (request.url.encodedPath.endsWith("ENT-1")) {
                    respond("Not Found", HttpStatusCode.NotFound)
                } else {
                    respond("", HttpStatusCode.OK)
                }
            },
        )
        val manager = EntregaSyncManager(repo, EntregaApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(0, resultado.enviados)
        assertTrue(repo.sincronizadas.isEmpty())
        assertTrue(repo.erroresMarcados.isEmpty(), "un 404 de ruta inexistente no debe marcar la entrega con error permanente")
    }

    @Test
    fun `un 404 con errores de validacion SI se trata como error de datos, no corta el ciclo`() = runBlocking {
        val repo = RepositorioFake(pendientesIniciales = listOf(entrega("ENT-1"), entrega("ENT-2")))
        val client = clienteMock(
            MockEngine { request ->
                if (request.url.encodedPath.endsWith("ENT-1")) {
                    respond(
                        """{"message":"No encontrado","errors":{"proveedor_id":["no existe"]}}""",
                        HttpStatusCode.NotFound,
                        jsonHeaders(),
                    )
                } else {
                    respond("", HttpStatusCode.OK)
                }
            },
        )
        val manager = EntregaSyncManager(repo, EntregaApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertEquals(null, resultado.error)
        assertEquals(1, resultado.enviados)
        assertEquals(listOf("ENT-1"), repo.erroresMarcados.map { it.first })
    }

    @Test
    fun `un 405 corta el ciclo, no marca error permanente (verbo no soportado por la ruta)`() = runBlocking {
        val repo = RepositorioFake(pendientesIniciales = listOf(entrega("ENT-1"), entrega("ENT-2")))
        val client = clienteMock(
            MockEngine { request ->
                if (request.url.encodedPath.endsWith("ENT-1")) {
                    respond("Method Not Allowed", HttpStatusCode.MethodNotAllowed)
                } else {
                    respond("", HttpStatusCode.OK)
                }
            },
        )
        val manager = EntregaSyncManager(repo, EntregaApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(0, resultado.enviados)
        assertTrue(repo.sincronizadas.isEmpty())
        assertTrue(repo.erroresMarcados.isEmpty())
    }

    @Test
    fun `un 409 de conflicto tambien se trata como error de cliente, no corta el ciclo`() = runBlocking {
        val repo = RepositorioFake(pendientesIniciales = listOf(entrega("ENT-1"), entrega("ENT-2")))
        val client = clienteMock(
            MockEngine { request ->
                if (request.url.encodedPath.endsWith("ENT-1")) {
                    respond("""{"message":"Conflicto"}""", HttpStatusCode.Conflict, jsonHeaders())
                } else {
                    respond("", HttpStatusCode.OK)
                }
            },
        )
        val manager = EntregaSyncManager(repo, EntregaApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertEquals(null, resultado.error)
        assertEquals(1, resultado.enviados)
        assertEquals(listOf("ENT-2"), repo.sincronizadas)
        assertEquals(listOf("ENT-1"), repo.erroresMarcados.map { it.first })
    }
}
