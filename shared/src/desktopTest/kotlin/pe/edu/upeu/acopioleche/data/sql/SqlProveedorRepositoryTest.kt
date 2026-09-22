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

    private fun proveedor(id: String, nombre: String) = Proveedor(
        id = id,
        nombre = nombre,
        documento = "00000000",
        telefono = "999999999",
        sector = Sector.NORTE,
        entregaDirectaEnPlanta = false,
        numeroVacas = 1,
        calificacion = CalificacionProveedor.A,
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
}
