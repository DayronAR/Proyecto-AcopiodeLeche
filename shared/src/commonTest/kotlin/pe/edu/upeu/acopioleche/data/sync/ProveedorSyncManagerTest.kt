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
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import pe.edu.upeu.acopioleche.data.remote.api.ProveedorApi
import pe.edu.upeu.acopioleche.domain.model.CalificacionProveedor
import pe.edu.upeu.acopioleche.domain.model.Proveedor
import pe.edu.upeu.acopioleche.domain.model.Sector
import pe.edu.upeu.acopioleche.domain.repository.ProveedorRepository
import pe.edu.upeu.acopioleche.domain.sync.AccionPendiente
import pe.edu.upeu.acopioleche.domain.sync.CambioPendiente

/**
 * Cubre [ProveedorSyncManager] contra un backend simulado con Ktor `MockEngine`: push, pull,
 * idempotencia, fallo de red/5xx (transitorio, corta el ciclo completo, push y pull) y 4xx de
 * datos (no corta el ciclo, marca ESE proveedor con error y sigue con el resto) — mismo criterio
 * que [EntregaSyncManager], ver ahí el detalle completo de
 * [pe.edu.upeu.acopioleche.data.remote.api.ValidacionRemotaException.esErrorDeDatos].
 */
class ProveedorSyncManagerTest {

    private val proveedorDeEjemplo = Proveedor(
        id = "P-014",
        nombre = "Rosa Quispe Mamani",
        documento = "41028573",
        telefono = "951034221",
        sector = Sector.NORTE,
        entregaDirectaEnPlanta = false,
        numeroVacas = 9,
        calificacion = CalificacionProveedor.A,
    )

    private fun proveedorJson(
        id: String = "P-014",
        nombre: String = "Rosa Quispe Mamani",
        actualizadoEn: String = "2026-09-10T08:30:00",
        eliminado: Boolean = false,
    ): String =
        """
        {
          "id": "$id",
          "nombre": "$nombre",
          "documento": "41028573",
          "telefono": "951034221",
          "sector": "Sector Norte",
          "entrega_directa_en_planta": false,
          "numero_vacas": 9,
          "calificacion": "A",
          "activo": true,
          "actualizado_en": "$actualizadoEn",
          "eliminado": $eliminado
        }
        """.trimIndent()

    private fun clienteMock(engine: MockEngine): HttpClient =
        HttpClient(engine) {
            expectSuccess = false
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true })
            }
        }

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

    private class RepositorioFake(
        pendientesIniciales: List<CambioPendiente<Proveedor>> = emptyList(),
    ) : ProveedorRepository {
        val sincronizados = mutableListOf<Pair<String, LocalDateTime>>()
        val eliminacionesConfirmadas = mutableListOf<String>()
        val cambiosRemotosAplicados = mutableListOf<Pair<String, LocalDateTime>>()
        val eliminacionesRemotasAplicadas = mutableListOf<Pair<String, LocalDateTime>>()
        val erroresMarcados = mutableListOf<Pair<String, String>>()
        val reintentosPedidos = mutableListOf<String>()
        private val pendientes = MutableStateFlow(pendientesIniciales)

        override fun observarProveedores(): Flow<List<Proveedor>> = MutableStateFlow(emptyList())
        override fun observarProveedoresDeRuta(acopiadorId: String): Flow<List<Proveedor>> = MutableStateFlow(emptyList())
        override suspend fun guardar(proveedor: Proveedor) = Unit
        override suspend fun actualizar(proveedor: Proveedor) = Unit
        override suspend fun eliminar(id: String) = Unit
        override fun observarPendientesDeSincronizar(): Flow<List<CambioPendiente<Proveedor>>> = pendientes
        override suspend fun marcarSincronizado(id: String, actualizadoEn: LocalDateTime) {
            sincronizados += id to actualizadoEn
        }
        override suspend fun confirmarEliminacionRemota(id: String) {
            eliminacionesConfirmadas += id
        }
        override suspend fun aplicarCambioRemoto(proveedor: Proveedor, actualizadoEn: LocalDateTime) {
            cambiosRemotosAplicados += proveedor.id to actualizadoEn
        }
        override suspend fun aplicarEliminacionRemota(id: String, actualizadoEn: LocalDateTime) {
            eliminacionesRemotasAplicadas += id to actualizadoEn
        }
        override suspend fun marcarErrorSincronizacion(id: String, motivo: String) {
            erroresMarcados += id to motivo
        }
        override suspend fun reintentarSincronizacion(id: String) {
            reintentosPedidos += id
        }
        override fun observarConErrorDeSincronizacion(): Flow<List<Pair<Proveedor, String>>> = MutableStateFlow(emptyList())
    }

    @Test
    fun `push de un CREAR pendiente marca sincronizado con el actualizado_en de la respuesta`() = runBlocking {
        val repo = RepositorioFake(
            pendientesIniciales = listOf(
                CambioPendiente(proveedorDeEjemplo, AccionPendiente.CREAR, LocalDateTime(2026, 9, 10, 8, 0, 0)),
            ),
        )
        val client = clienteMock(
            MockEngine { request ->
                when (request.method) {
                    HttpMethod.Post -> respond(proveedorJson(actualizadoEn = "2026-09-10T08:30:05"), HttpStatusCode.Created, jsonHeaders())
                    else -> respond("[]", HttpStatusCode.OK, jsonHeaders())
                }
            },
        )
        val manager = ProveedorSyncManager(repo, ProveedorApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertEquals(1, resultado.enviados)
        assertEquals(0, resultado.recibidos)
        assertEquals(listOf("P-014" to LocalDateTime.parse("2026-09-10T08:30:05")), repo.sincronizados)
    }

    @Test
    fun `push de un ELIMINAR pendiente confirma la eliminacion remota`() = runBlocking {
        val repo = RepositorioFake(
            pendientesIniciales = listOf(
                CambioPendiente(proveedorDeEjemplo, AccionPendiente.ELIMINAR, LocalDateTime(2026, 9, 10, 8, 0, 0)),
            ),
        )
        val client = clienteMock(
            MockEngine { request ->
                when (request.method) {
                    HttpMethod.Delete -> respond("", HttpStatusCode.NoContent)
                    else -> respond("[]", HttpStatusCode.OK, jsonHeaders())
                }
            },
        )
        val manager = ProveedorSyncManager(repo, ProveedorApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertEquals(1, resultado.enviados)
        assertEquals(listOf("P-014"), repo.eliminacionesConfirmadas)
    }

    @Test
    fun `pull sin pendientes locales aplica cada proveedor del listado remoto`() = runBlocking {
        val repo = RepositorioFake()
        val client = clienteMock(
            MockEngine { request ->
                assertEquals(HttpMethod.Get, request.method)
                respond(
                    "[${proveedorJson(id = "P-014")}, ${proveedorJson(id = "P-027", nombre = "Elías Cutipa Apaza", eliminado = true)}]",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
            },
        )
        val manager = ProveedorSyncManager(repo, ProveedorApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertEquals(0, resultado.enviados)
        assertEquals(2, resultado.recibidos)
        assertEquals(listOf("P-014"), repo.cambiosRemotosAplicados.map { it.first })
        assertEquals(listOf("P-027"), repo.eliminacionesRemotasAplicadas.map { it.first })
    }

    @Test
    fun `un fallo de red no lanza excepcion, reporta error y no pierde lo ya enviado antes del fallo`() = runBlocking {
        val repo = RepositorioFake(
            pendientesIniciales = listOf(
                CambioPendiente(proveedorDeEjemplo, AccionPendiente.CREAR, LocalDateTime(2026, 9, 10, 8, 0, 0)),
            ),
        )
        val client = clienteMock(
            MockEngine { request ->
                when (request.method) {
                    HttpMethod.Post -> respond(proveedorJson(), HttpStatusCode.Created, jsonHeaders())
                    else -> throw RuntimeException("Sin conexión con el servidor")
                }
            },
        )
        val manager = ProveedorSyncManager(repo, ProveedorApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(1, resultado.enviados)
        assertEquals(listOf("P-014" to LocalDateTime.parse("2026-09-10T08:30:00")), repo.sincronizados)
        assertTrue(repo.cambiosRemotosAplicados.isEmpty())
    }

    @Test
    fun `un error 500 del servidor durante el pull se reporta como error sin lanzar excepcion`() = runBlocking {
        val repo = RepositorioFake()
        val client = clienteMock(MockEngine { respond("Internal Server Error", HttpStatusCode.InternalServerError) })
        val manager = ProveedorSyncManager(repo, ProveedorApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(0, resultado.recibidos)
    }

    @Test
    fun `un 422 marca ESE proveedor con error y el ciclo continua con los demas`() = runBlocking {
        val repo = RepositorioFake(
            pendientesIniciales = listOf(
                CambioPendiente(proveedorDeEjemplo, AccionPendiente.CREAR, LocalDateTime(2026, 9, 10, 8, 0, 0)),
                CambioPendiente(
                    proveedorDeEjemplo.copy(id = "P-027", nombre = "Elías Cutipa Apaza"),
                    AccionPendiente.CREAR,
                    LocalDateTime(2026, 9, 10, 8, 0, 0),
                ),
            ),
        )
        var vezPost = 0
        val client = clienteMock(
            MockEngine { request ->
                when (request.method) {
                    HttpMethod.Post -> {
                        vezPost++
                        if (vezPost == 1) {
                            respond(
                                """{"message":"El id debe ser un UUID","errors":{"id":["formato inválido"]}}""",
                                HttpStatusCode.UnprocessableEntity,
                                jsonHeaders(),
                            )
                        } else {
                            respond(proveedorJson(id = "P-027", nombre = "Elías Cutipa Apaza"), HttpStatusCode.Created, jsonHeaders())
                        }
                    }
                    else -> respond("[]", HttpStatusCode.OK, jsonHeaders())
                }
            },
        )
        val manager = ProveedorSyncManager(repo, ProveedorApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertEquals(null, resultado.error)
        assertEquals(1, resultado.enviados)
        assertEquals(listOf("P-027"), repo.sincronizados.map { it.first })
        assertEquals(1, repo.erroresMarcados.size)
        assertEquals("P-014", repo.erroresMarcados.single().first)
    }

    @Test
    fun `un 404 sin body de validacion corta el ciclo, no marca error permanente (ruta inexistente en el servidor)`() = runBlocking {
        val repo = RepositorioFake(
            pendientesIniciales = listOf(
                CambioPendiente(proveedorDeEjemplo, AccionPendiente.CREAR, LocalDateTime(2026, 9, 10, 8, 0, 0)),
                CambioPendiente(
                    proveedorDeEjemplo.copy(id = "P-027", nombre = "Elías Cutipa Apaza"),
                    AccionPendiente.CREAR,
                    LocalDateTime(2026, 9, 10, 8, 0, 0),
                ),
            ),
        )
        val client = clienteMock(
            MockEngine { request ->
                when (request.method) {
                    HttpMethod.Post -> respond("Not Found", HttpStatusCode.NotFound)
                    else -> respond("[]", HttpStatusCode.OK, jsonHeaders())
                }
            },
        )
        val manager = ProveedorSyncManager(repo, ProveedorApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(0, resultado.enviados)
        assertTrue(repo.sincronizados.isEmpty())
        assertTrue(repo.erroresMarcados.isEmpty(), "un 404 de ruta inexistente no debe marcar el proveedor con error permanente")
    }

    @Test
    fun `un 405 corta el ciclo, no marca error permanente (verbo no soportado por la ruta)`() = runBlocking {
        val repo = RepositorioFake(
            pendientesIniciales = listOf(
                CambioPendiente(proveedorDeEjemplo, AccionPendiente.CREAR, LocalDateTime(2026, 9, 10, 8, 0, 0)),
                CambioPendiente(
                    proveedorDeEjemplo.copy(id = "P-027", nombre = "Elías Cutipa Apaza"),
                    AccionPendiente.CREAR,
                    LocalDateTime(2026, 9, 10, 8, 0, 0),
                ),
            ),
        )
        val client = clienteMock(
            MockEngine { request ->
                when (request.method) {
                    HttpMethod.Post -> respond("Method Not Allowed", HttpStatusCode.MethodNotAllowed)
                    else -> respond("[]", HttpStatusCode.OK, jsonHeaders())
                }
            },
        )
        val manager = ProveedorSyncManager(repo, ProveedorApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(0, resultado.enviados)
        assertTrue(repo.sincronizados.isEmpty())
        assertTrue(repo.erroresMarcados.isEmpty())
    }

    @Test
    fun `un 500 durante el push corta el ciclo entero, no marca ningun error permanente`() = runBlocking {
        val repo = RepositorioFake(
            pendientesIniciales = listOf(
                CambioPendiente(proveedorDeEjemplo, AccionPendiente.CREAR, LocalDateTime(2026, 9, 10, 8, 0, 0)),
                CambioPendiente(
                    proveedorDeEjemplo.copy(id = "P-027", nombre = "Elías Cutipa Apaza"),
                    AccionPendiente.CREAR,
                    LocalDateTime(2026, 9, 10, 8, 0, 0),
                ),
            ),
        )
        val client = clienteMock(MockEngine { respond("Internal Server Error", HttpStatusCode.InternalServerError) })
        val manager = ProveedorSyncManager(repo, ProveedorApi(client, baseUrl = { "http://test/api" }))

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(0, resultado.enviados)
        assertTrue(repo.sincronizados.isEmpty())
        assertTrue(repo.erroresMarcados.isEmpty(), "un 500 es transitorio: no debe marcar ningún proveedor con error permanente")
    }
}
