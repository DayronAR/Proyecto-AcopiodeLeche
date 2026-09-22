package pe.edu.upeu.acopioleche.data.sync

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
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import pe.edu.upeu.acopioleche.data.fake.FakeEstadoSincronizacionRepository
import pe.edu.upeu.acopioleche.data.fake.FakePrecioTemporadaRepository
import pe.edu.upeu.acopioleche.data.fake.FakeRangoCalidadRepository
import pe.edu.upeu.acopioleche.data.fake.FakeTokenStorage
import pe.edu.upeu.acopioleche.data.fake.FakeUsuarioRepository
import pe.edu.upeu.acopioleche.data.remote.v1.AuthApiV1
import pe.edu.upeu.acopioleche.data.remote.v1.SyncApiV1
import pe.edu.upeu.acopioleche.di.SesionActivaHolder
import pe.edu.upeu.acopioleche.di.SesionManager
import pe.edu.upeu.acopioleche.domain.model.CentroAcopio
import pe.edu.upeu.acopioleche.domain.model.ParametroCalidad
import pe.edu.upeu.acopioleche.domain.model.Proveedor
import pe.edu.upeu.acopioleche.domain.model.ResultadoEliminacionRuta
import pe.edu.upeu.acopioleche.domain.model.RolUsuario
import pe.edu.upeu.acopioleche.domain.model.RutaAcopio
import pe.edu.upeu.acopioleche.domain.model.SesionActiva
import pe.edu.upeu.acopioleche.domain.repository.CentroAcopioRepository
import pe.edu.upeu.acopioleche.domain.repository.ProveedorRepository
import pe.edu.upeu.acopioleche.domain.repository.RutaRepository
import pe.edu.upeu.acopioleche.domain.sync.CambioPendiente

/**
 * Cubre [BajadaSyncManager] contra un backend simulado (Ktor `MockEngine`), siguiendo el mismo
 * patrón que [ProveedorSyncManagerTest]: parseo de cada lista del contrato, upsert por id,
 * desactivación sin borrado, manejo de 401 y persistencia de `servidor_hasta`
 * (`docs/api-contrato.md`, Fase 3). Las entregas pendientes de envío no se prueban acá porque
 * este manager estructuralmente no recibe ningún `EntregaRepository` — no hay forma de que las
 * toque (ver KDoc de [BajadaSyncManager]).
 */
class BajadaSyncManagerTest {

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

    private class RutaRepoDePrueba : RutaRepository {
        val porId = linkedMapOf<String, RutaAcopio>()
        override fun observarRutaDelDia(acopiadorId: String, fecha: LocalDate): Flow<RutaAcopio?> = MutableStateFlow(null)
        override fun observarTodasRutas(): Flow<List<RutaAcopio>> = MutableStateFlow(porId.values.toList())
        override suspend fun asignarRuta(ruta: RutaAcopio) { porId[ruta.id] = ruta }
        override suspend fun actualizarRuta(ruta: RutaAcopio) { porId[ruta.id] = ruta }
        override suspend fun cerrarRuta(rutaId: String, volumenTotalDescargado: Double): Boolean = false
        override suspend fun eliminarRuta(rutaId: String): ResultadoEliminacionRuta = ResultadoEliminacionRuta.NoEncontrada
    }

    private class ProveedorRepoDePrueba : ProveedorRepository {
        val porId = linkedMapOf<String, Proveedor>()
        override fun observarProveedores(): Flow<List<Proveedor>> = MutableStateFlow(porId.values.toList())
        override fun observarProveedoresDeRuta(acopiadorId: String): Flow<List<Proveedor>> = MutableStateFlow(emptyList())
        override suspend fun guardar(proveedor: Proveedor) { porId[proveedor.id] = proveedor }
        override suspend fun actualizar(proveedor: Proveedor) { porId[proveedor.id] = proveedor }
        override suspend fun eliminar(id: String) { porId.remove(id) }
        override fun observarPendientesDeSincronizar(): Flow<List<CambioPendiente<Proveedor>>> = MutableStateFlow(emptyList())
        override suspend fun marcarSincronizado(id: String, actualizadoEn: LocalDateTime) = Unit
        override suspend fun confirmarEliminacionRemota(id: String) = Unit
        override suspend fun aplicarCambioRemoto(proveedor: Proveedor, actualizadoEn: LocalDateTime) { porId[proveedor.id] = proveedor }
        override suspend fun aplicarEliminacionRemota(id: String, actualizadoEn: LocalDateTime) { porId.remove(id) }
        override suspend fun marcarErrorSincronizacion(id: String, motivo: String) = Unit
        override suspend fun reintentarSincronizacion(id: String) = Unit
        override fun observarConErrorDeSincronizacion(): Flow<List<Pair<Proveedor, String>>> = MutableStateFlow(emptyList())
    }

    private class CentroRepoDePrueba : CentroAcopioRepository {
        val porId = linkedMapOf<String, CentroAcopio>()
        override fun observarCentros(): Flow<List<CentroAcopio>> = MutableStateFlow(porId.values.toList())
        override suspend fun guardar(centro: CentroAcopio) { porId[centro.id] = centro }
        override suspend fun actualizar(centro: CentroAcopio) { porId[centro.id] = centro }
        override suspend fun eliminar(id: String) { porId.remove(id) }
    }

    private fun respuestaBajadaJson(
        servidorHasta: String = "2026-09-22T14:30:00-05:00",
        proveedorActivo: Boolean = true,
        centroActivo: Boolean = true,
    ): String =
        """
        {
          "servidor_hasta": "$servidorHasta",
          "rutas": [
            {
              "id": "RUTA-UUID-1",
              "nombre": "Ruta Huata Centro - Mañana",
              "acopiador_id": "ACOP-UUID-1",
              "centro_sector_id": "CENTRO-UUID-1",
              "fecha": "2026-09-22",
              "estado": "EN_CURSO",
              "volumen_descargado_litros": null,
              "fecha_hora_cierre": null,
              "actualizado_en": "2026-09-22T06:15:00-05:00",
              "paradas": [
                {
                  "id": "PARADA-UUID-1",
                  "orden": 1,
                  "proveedor_id": "PROV-UUID-1",
                  "estado_parada": "PENDIENTE",
                  "ubicacion": {
                    "id": "UBI-UUID-1",
                    "nombre": "Establo principal",
                    "latitud": "-15.842300",
                    "longitud": "-70.021500",
                    "referencia": "Frente a la escuela primaria"
                  }
                }
              ]
            }
          ],
          "proveedores": [
            {
              "id": "PROV-UUID-1",
              "nombre": "Rosa Quispe Mamani",
              "documento": "41028573",
              "telefono": "951034221",
              "sector": "Sector Norte",
              "entrega_directa_en_planta": false,
              "numero_vacas": 9,
              "calificacion": "A",
              "activo": $proveedorActivo,
              "actualizado_en": "2026-09-10T08:30:00-05:00"
            }
          ],
          "centros_acopio": [
            {
              "id": "CENTRO-UUID-1",
              "nombre": "Huata Centro",
              "ubicacion": "Plaza principal de Huata",
              "latitud": "-15.840000",
              "longitud": "-70.020000",
              "capacidad_litros_dia": "5000.00",
              "capacidad_tanque_litros": "2000.00",
              "tipo_centro": "CENTRO_SECTOR",
              "activo": $centroActivo,
              "actualizado_en": "2026-09-14T08:00:00-05:00"
            }
          ],
          "precios_temporada": [
            {
              "id": "PRECIO-UUID-1",
              "nombre_temporada": "Temporada seca 2026",
              "fecha_inicio": "2026-05-01",
              "fecha_fin": "2026-10-31",
              "precio_por_litro": "1.350",
              "actualizado_en": "2026-04-28T09:00:00-05:00"
            }
          ],
          "rangos_calidad": [
            {
              "id": "RANGO-UUID-1",
              "parametro": "DENSIDAD",
              "rango_min": "1.028",
              "rango_max": "1.034",
              "actualizado_en": "2026-01-15T10:00:00-05:00"
            }
          ]
        }
        """.trimIndent()

    private class Escenario(
        val rutaRepo: RutaRepoDePrueba = RutaRepoDePrueba(),
        val proveedorRepo: ProveedorRepoDePrueba = ProveedorRepoDePrueba(),
        val centroRepo: CentroRepoDePrueba = CentroRepoDePrueba(),
        val precioRepo: FakePrecioTemporadaRepository = FakePrecioTemporadaRepository(),
        val rangoRepo: FakeRangoCalidadRepository = FakeRangoCalidadRepository(),
        val estadoRepo: FakeEstadoSincronizacionRepository = FakeEstadoSincronizacionRepository(),
        val sesionManager: SesionManager = SesionManager(
            AuthApiV1(HttpClient(MockEngine { respond("{}", HttpStatusCode.OK) })),
            FakeTokenStorage(),
            FakeUsuarioRepository(),
        ),
    ) {
        fun manager(engine: MockEngine): BajadaSyncManager {
            val client = HttpClient(engine) {
                expectSuccess = false
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            }
            return BajadaSyncManager(
                syncApi = SyncApiV1(client, baseUrl = { "http://test/api/v1" }),
                rutaRepository = rutaRepo,
                proveedorRepository = proveedorRepo,
                centroAcopioRepository = centroRepo,
                precioTemporadaRepository = precioRepo,
                rangoCalidadRepository = rangoRepo,
                estadoSincronizacionRepository = estadoRepo,
                sesionManager = sesionManager,
            )
        }
    }

    @Test
    fun `bajada exitosa parsea rutas con paradas y ubicacion, proveedores, centros, precios y rangos`() = runBlocking {
        val escenario = Escenario()
        val manager = escenario.manager(MockEngine { respond(respuestaBajadaJson(), HttpStatusCode.OK, jsonHeaders()) })

        val resultado = manager.sincronizar()

        assertEquals(5, resultado.recibidos)
        assertNull(resultado.error)

        val ruta = escenario.rutaRepo.porId.getValue("RUTA-UUID-1")
        assertEquals(1, ruta.paradas.size)
        val ubicacion = ruta.paradas.single().ubicacion
        assertNotNull(ubicacion)
        assertEquals("Establo principal", ubicacion.nombre)
        assertEquals(-15.8423, ubicacion.latitud)

        val proveedor = escenario.proveedorRepo.porId.getValue("PROV-UUID-1")
        assertEquals("Rosa Quispe Mamani", proveedor.nombre)

        val centro = escenario.centroRepo.porId.getValue("CENTRO-UUID-1")
        assertEquals(5000.00, centro.capacidadLitrosDia)

        val precio = escenario.precioRepo.observarPrecios().value.single { it.id == "PRECIO-UUID-1" }
        assertEquals(1.350, precio.precioPorLitro)

        val rango = escenario.rangoRepo.observarRangos().value.single()
        assertEquals(ParametroCalidad.DENSIDAD, rango.parametro)
        assertEquals(1.028, rango.rangoMin)
    }

    @Test
    fun `upsertar por id sobreescribe un registro existente en vez de duplicarlo`() = runBlocking {
        val escenario = Escenario()
        val manager1 = escenario.manager(MockEngine { respond(respuestaBajadaJson(), HttpStatusCode.OK, jsonHeaders()) })
        manager1.sincronizar()

        val manager2 = escenario.manager(
            MockEngine { respond(respuestaBajadaJson(servidorHasta = "2026-09-22T15:00:00-05:00"), HttpStatusCode.OK, jsonHeaders()) },
        )
        manager2.sincronizar()

        assertEquals(1, escenario.rutaRepo.porId.size)
        assertEquals(1, escenario.proveedorRepo.porId.size)
        assertEquals(1, escenario.centroRepo.porId.size)
        assertEquals(1, escenario.rangoRepo.observarRangos().value.size)
    }

    @Test
    fun `un proveedor con activo=false se guarda igual, no se elimina`() = runBlocking {
        val escenario = Escenario()
        val manager = escenario.manager(
            MockEngine { respond(respuestaBajadaJson(proveedorActivo = false), HttpStatusCode.OK, jsonHeaders()) },
        )

        manager.sincronizar()

        val proveedor = escenario.proveedorRepo.porId.getValue("PROV-UUID-1")
        assertEquals(false, proveedor.activo)
    }

    @Test
    fun `un centro con activo=false se guarda igual, no se elimina`() = runBlocking {
        val escenario = Escenario()
        val manager = escenario.manager(
            MockEngine { respond(respuestaBajadaJson(centroActivo = false), HttpStatusCode.OK, jsonHeaders()) },
        )

        manager.sincronizar()

        val centro = escenario.centroRepo.porId.getValue("CENTRO-UUID-1")
        assertEquals(false, centro.activo)
    }

    @Test
    fun `un 401 cierra la sesion local`() = runBlocking {
        try {
            val escenario = Escenario()
            escenario.sesionManager.iniciarSesion(
                sesion = SesionActiva(usuarioId = "A-01", nombreCompleto = "Juan Mamani", rol = RolUsuario.ACOPIADOR, centroAcopioId = "CA-002"),
                token = "tok-vencido",
            )
            val manager = escenario.manager(MockEngine { respond("""{"message":"Unauthenticated."}""", HttpStatusCode.Unauthorized, jsonHeaders()) })

            val resultado = manager.sincronizar()

            assertNotNull(resultado.error)
            assertNull(SesionActivaHolder.sesion.value)
        } finally {
            SesionActivaHolder.cerrar()
        }
    }

    @Test
    fun `servidor_hasta se guarda tras una bajada exitosa y se manda como desde en la siguiente`() = runBlocking {
        val escenario = Escenario()
        var desdeRecibido: String? = null
        val manager1 = escenario.manager(
            MockEngine { request ->
                assertNull(request.url.parameters["desde"])
                respond(respuestaBajadaJson(servidorHasta = "2026-09-22T14:30:00-05:00"), HttpStatusCode.OK, jsonHeaders())
            },
        )
        manager1.sincronizar()
        assertEquals(Instant.parse("2026-09-22T14:30:00-05:00"), escenario.estadoRepo.obtenerServidorHasta())

        val manager2 = escenario.manager(
            MockEngine { request ->
                desdeRecibido = request.url.parameters["desde"]
                respond(respuestaBajadaJson(), HttpStatusCode.OK, jsonHeaders())
            },
        )
        manager2.sincronizar()

        assertEquals("2026-09-22T14:30:00-05:00", desdeRecibido)
    }

    @Test
    fun `si la bajada falla no se actualiza el servidor_hasta guardado`() = runBlocking {
        val escenario = Escenario()
        val previo = Instant.parse("2026-09-01T00:00:00Z")
        escenario.estadoRepo.guardarServidorHasta(previo)
        val manager = escenario.manager(MockEngine { respond("Internal Server Error", HttpStatusCode.InternalServerError) })

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertEquals(previo, escenario.estadoRepo.obtenerServidorHasta())
    }

    @Test
    fun `sin conexion no lanza excepcion y reporta error sin tocar los repositorios`() = runBlocking {
        val escenario = Escenario()
        val manager = escenario.manager(MockEngine { throw RuntimeException("sin señal") })

        val resultado = manager.sincronizar()

        assertNotNull(resultado.error)
        assertTrue(escenario.proveedorRepo.porId.isEmpty())
        assertTrue(escenario.rutaRepo.porId.isEmpty())
    }
}
