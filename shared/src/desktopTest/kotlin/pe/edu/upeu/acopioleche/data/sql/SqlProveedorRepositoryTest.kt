package pe.edu.upeu.acopioleche.data.sql

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import pe.edu.upeu.acopioleche.data.sqldelight.AcopioLecheDatabase
import pe.edu.upeu.acopioleche.domain.model.CalificacionProveedor
import pe.edu.upeu.acopioleche.domain.model.Proveedor
import pe.edu.upeu.acopioleche.domain.model.Sector

/**
 * Estas pruebas fijan el reloj por defecto de la JVM a un huso NO-UTC (`America/Lima`, UTC-5)
 * antes de correr, para demostrar que la sincronización de Proveedor compara correctamente sin
 * importar la zona horaria del dispositivo (ver `SqlProveedorRepository.ahora()`).
 */
class SqlProveedorRepositoryTest {

    private val archivo = File.createTempFile("acopioleche-test-", ".db")
    private val url = "jdbc:sqlite:${archivo.absolutePath}"
    private lateinit var zonaOriginal: java.util.TimeZone

    @BeforeTest
    fun fijarHusoNoUtc() {
        zonaOriginal = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Lima"))
    }

    @AfterTest
    fun restaurar() {
        java.util.TimeZone.setDefault(zonaOriginal)
        archivo.delete()
    }

    private fun abrirRepositorio(): SqlProveedorRepository {
        val driver = JdbcSqliteDriver(url)
        if (!archivo.exists() || archivo.length() == 0L) {
            AcopioLecheDatabase.Schema.create(driver)
        }
        return SqlProveedorRepository(AcopioLecheDatabase(driver))
    }

    private fun proveedor(id: String, nombre: String, latitud: Double? = null, longitud: Double? = null) = Proveedor(
        id = id,
        nombre = nombre,
        documento = "00000000",
        telefono = "999999999",
        sector = Sector.NORTE,
        entregaDirectaEnPlanta = false,
        numeroVacas = 1,
        calificacion = CalificacionProveedor.A,
        latitud = latitud,
        longitud = longitud,
    )

    @Test
    fun `ahora() marca la edicion pendiente en UTC, no en la zona horaria del sistema (America Lima)`() = runBlocking {
        val repo = abrirRepositorio()
        val esperadoUtc = Clock.System.now().toLocalDateTime(TimeZone.UTC)

        repo.guardar(proveedor(id = "P-900", nombre = "Prueba Huso"))

        val pendiente = repo.observarPendientesDeSincronizar().first().single { it.entidad.id == "P-900" }
        val diferenciaSegundos = kotlin.math.abs(
            (pendiente.actualizadoEn.toInstantUtc() - esperadoUtc.toInstantUtc()).inWholeSeconds,
        )
        assertTrue(diferenciaSegundos < 5, "actualizadoEn=${pendiente.actualizadoEn} no está cerca de $esperadoUtc (UTC)")
        // Si `ahora()` todavía usara TimeZone.currentSystemDefault(), en America/Lima (UTC-5) esta
        // marca aparecería ~5 horas antes que la hora UTC real — justo el bug que corrige este commit.
        val diferenciaConLocalIncorrecta = kotlin.math.abs(
            (pendiente.actualizadoEn.toInstantUtc() - Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).toInstantUtc()).inWholeMinutes,
        )
        assertTrue(diferenciaConLocalIncorrecta >= 4 * 60, "la corrección no tiene efecto: el sistema ya está en UTC")
    }

    @Test
    fun `aplicarCambioRemoto no sobrescribe una edicion local mas reciente, incluso con el dispositivo en un huso no-UTC`() = runBlocking {
        val repo = abrirRepositorio()

        // Edición local "ahora" (America/Lima de facto, pero ahora() ya la guarda en UTC).
        repo.guardar(proveedor(id = "P-901", nombre = "Local Reciente"))

        // Cambio remoto que en UTC real ocurrió 2 horas ANTES que la edición local — debe perder
        // la comparación "el más reciente gana", pase lo que pase con la zona del dispositivo.
        val actualizadoEnRemotoMasViejo = Clock.System.now().minus(2.hours).toLocalDateTime(TimeZone.UTC)
        repo.aplicarCambioRemoto(proveedor(id = "P-901", nombre = "Remoto Viejo"), actualizadoEnRemotoMasViejo)

        val resultado = repo.observarProveedores().first().single { it.id == "P-901" }
        assertEquals("Local Reciente", resultado.nombre)
    }

    @Test
    fun `aplicarCambioRemoto SI sobrescribe cuando el cambio remoto es realmente mas reciente`() = runBlocking {
        val repo = abrirRepositorio()

        repo.guardar(proveedor(id = "P-902", nombre = "Local Viejo"))

        val actualizadoEnRemotoMasNuevo = Clock.System.now().plus(2.hours).toLocalDateTime(TimeZone.UTC)
        repo.aplicarCambioRemoto(proveedor(id = "P-902", nombre = "Remoto Reciente"), actualizadoEnRemotoMasNuevo)

        val resultado = repo.observarProveedores().first().single { it.id == "P-902" }
        assertEquals("Remoto Reciente", resultado.nombre)
    }

    /** Reinterpreta un `LocalDateTime` como si fuera un instante UTC, para poder restarlos. */
    private fun LocalDateTime.toInstantUtc() = this.toInstant(TimeZone.UTC)

    // --- Ubicación (Fase mapas, ver 6.sqm) ---
    // Estas pruebas corren contra el esquema completo creado por Schema.create(), que aplica
    // 1.sqm..6.sqm en orden — si 6.sqm estuviera mal escrito (columna faltante, tipo incorrecto),
    // Schema.create() fallaría antes de llegar a ejecutar el test.

    @Test
    fun `guardar persiste latitud y longitud y se recuperan intactas`() = runBlocking {
        val repo = abrirRepositorio()

        repo.guardar(proveedor(id = "P-910", nombre = "Con Ubicacion", latitud = -15.75, longitud = -69.95))

        val guardado = repo.observarProveedores().first().single { it.id == "P-910" }
        assertEquals(-15.75, guardado.latitud)
        assertEquals(-69.95, guardado.longitud)
    }

    @Test
    fun `un proveedor guardado sin ubicacion persiste latitud y longitud nulas`() = runBlocking {
        val repo = abrirRepositorio()

        repo.guardar(proveedor(id = "P-911", nombre = "Sin Ubicacion"))

        val guardado = repo.observarProveedores().first().single { it.id == "P-911" }
        assertEquals(null, guardado.latitud)
        assertEquals(null, guardado.longitud)
    }

    @Test
    fun `actualizar reemplaza la ubicacion de un proveedor existente`() = runBlocking {
        val repo = abrirRepositorio()
        repo.guardar(proveedor(id = "P-912", nombre = "Reubicado", latitud = -15.70, longitud = -69.90))

        val actual = repo.observarProveedores().first().single { it.id == "P-912" }
        repo.actualizar(actual.copy(latitud = -15.80, longitud = -70.00))

        val actualizado = repo.observarProveedores().first().single { it.id == "P-912" }
        assertEquals(-15.80, actualizado.latitud)
        assertEquals(-70.00, actualizado.longitud)
    }

    @Test
    fun `aplicarCambioRemoto sobre un proveedor ya sincronizado NO borra su ubicacion local`() = runBlocking {
        // Reproduce el ciclo real de ProveedorSyncManager: guardar (queda pendiente) ->
        // marcarSincronizado (lo que hace el push al confirmar el alta/edición) -> aplicarCambioRemoto
        // con el listado completo del pull, que corre SIEMPRE, no solo cuando algo cambió. El DTO
        // remoto nunca trae latitud/longitud (ProveedorMapper/ProveedorDto no las serializan
        // todavía) — sin este resguardo, cada ciclo de sincronización borraba la ubicación que el
        // usuario acababa de guardar desde el formulario.
        val repo = abrirRepositorio()
        repo.guardar(proveedor(id = "P-913", nombre = "Con Ubicacion Sincronizada", latitud = -15.75, longitud = -69.95))
        repo.marcarSincronizado(id = "P-913", actualizadoEn = Clock.System.now().toLocalDateTime(TimeZone.UTC))

        // Mismo proveedor tal como lo devuelve ProveedorDto.toDomain(): sin latitud/longitud.
        val comoLoDevuelveElServidor = proveedor(id = "P-913", nombre = "Con Ubicacion Sincronizada")
        repo.aplicarCambioRemoto(comoLoDevuelveElServidor, Clock.System.now().toLocalDateTime(TimeZone.UTC))

        val resultado = repo.observarProveedores().first().single { it.id == "P-913" }
        assertEquals(-15.75, resultado.latitud)
        assertEquals(-69.95, resultado.longitud)
    }

    @Test
    fun `aplicarCambioRemoto mas reciente que gana la edicion local NO borra la ubicacion local`() = runBlocking {
        val repo = abrirRepositorio()
        repo.guardar(proveedor(id = "P-914", nombre = "Local Viejo Con Ubicacion", latitud = -15.75, longitud = -69.95))

        val actualizadoEnRemotoMasNuevo = Clock.System.now().plus(2.hours).toLocalDateTime(TimeZone.UTC)
        repo.aplicarCambioRemoto(proveedor(id = "P-914", nombre = "Remoto Reciente Sin Ubicacion"), actualizadoEnRemotoMasNuevo)

        val resultado = repo.observarProveedores().first().single { it.id == "P-914" }
        assertEquals("Remoto Reciente Sin Ubicacion", resultado.nombre)
        assertEquals(-15.75, resultado.latitud)
        assertEquals(-69.95, resultado.longitud)
    }

    @Test
    fun `aplicarCambioRemoto SI reemplaza la ubicacion cuando el remoto trae una propia`() = runBlocking {
        // Blinda contra una futura Fase donde el backend sí envíe coordenadas: en ese caso, un
        // valor remoto explícito debe ganar como cualquier otro campo, no quedar congelado en el
        // valor local para siempre.
        val repo = abrirRepositorio()
        repo.guardar(proveedor(id = "P-915", nombre = "Con Ubicacion Vieja", latitud = -15.70, longitud = -69.90))
        repo.marcarSincronizado(id = "P-915", actualizadoEn = Clock.System.now().toLocalDateTime(TimeZone.UTC))

        repo.aplicarCambioRemoto(
            proveedor(id = "P-915", nombre = "Con Ubicacion Vieja", latitud = -16.00, longitud = -70.50),
            Clock.System.now().toLocalDateTime(TimeZone.UTC),
        )

        val resultado = repo.observarProveedores().first().single { it.id == "P-915" }
        assertEquals(-16.00, resultado.latitud)
        assertEquals(-70.50, resultado.longitud)
    }
}
