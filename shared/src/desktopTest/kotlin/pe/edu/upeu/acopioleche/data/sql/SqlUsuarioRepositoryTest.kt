package pe.edu.upeu.acopioleche.data.sql

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlin.time.Clock
import pe.edu.upeu.acopioleche.data.sqldelight.AcopioLecheDatabase
import pe.edu.upeu.acopioleche.domain.model.ContrasenaHash
import pe.edu.upeu.acopioleche.domain.model.RolUsuario
import pe.edu.upeu.acopioleche.domain.model.Usuario
import pe.edu.upeu.acopioleche.domain.service.PasswordHasher

/**
 * Verifica la persistencia real de cuentas de usuario y control de intentos fallidos (RF-01, RNF-02, RNF-03)
 * usando SQLDelight sobre un archivo SQLite temporal.
 */
class SqlUsuarioRepositoryTest {

    private val archivo = File.createTempFile("acopioleche-user-test-", ".db")
    private val url = "jdbc:sqlite:${archivo.absolutePath}"

    @AfterTest
    fun limpiar() {
        archivo.delete()
    }

    private fun abrirRepositorio(): SqlUsuarioRepository {
        val driver = JdbcSqliteDriver(url)
        if (!archivo.exists() || archivo.length() == 0L) {
            AcopioLecheDatabase.Schema.create(driver)
        }
        return SqlUsuarioRepository(AcopioLecheDatabase(driver))
    }

    @Test
    fun buscarPorNombreUsuarioRetornaLasCuentasSemillaIniciales() {
        runBlocking {
            val repo = abrirRepositorio()

            val acopiador = repo.buscarPorNombreUsuario("jmamani")
            assertNotNull(acopiador)
            assertEquals("Juan Mamani", acopiador.nombreCompleto)
            assertEquals(RolUsuario.ACOPIADOR, acopiador.rol)

            val admin = repo.buscarPorNombreUsuario("admin")
            assertNotNull(admin)
            assertEquals("Elena Vargas", admin.nombreCompleto)
            assertEquals(RolUsuario.ADMINISTRADOR, admin.rol)
        }
    }

    @Test
    fun registrarIntentoFallidoIncrementaLosIntentosYSePersiste() {
        runBlocking {
            val repo = abrirRepositorio()
            val ahora = Clock.System.now()

            repo.registrarIntentoFallido("A-01", ahora)

            val acopiador = repo.buscarPorNombreUsuario("jmamani")
            assertNotNull(acopiador)
            assertEquals(1, acopiador.intentosFallidos)
            assertNotNull(acopiador.ultimoIntentoFallidoEn)
        }
    }

    @Test
    fun registrarLoginExitosoReiniciaElContadorDeIntentosFallidosACero() {
        runBlocking {
            val repo = abrirRepositorio()
            val ahora = Clock.System.now()

            repo.registrarIntentoFallido("A-01", ahora)
            repo.registrarLoginExitoso("A-01")

            val acopiador = repo.buscarPorNombreUsuario("jmamani")
            assertNotNull(acopiador)
            assertEquals(0, acopiador.intentosFallidos)
            assertNull(acopiador.ultimoIntentoFallidoEn)
        }
    }

    @Test
    fun losDatosDeUsuarioYEstadoDeIntentosSobrevivenAlReabrirLaBaseDeDatos() {
        runBlocking {
            val primeraApertura = abrirRepositorio()
            val ahora = Clock.System.now()
            primeraApertura.registrarIntentoFallido("A-01", ahora)

            val segundaApertura = abrirRepositorio()
            val acopiador = segundaApertura.buscarPorNombreUsuario("jmamani")

            assertNotNull(acopiador)
            assertEquals(1, acopiador.intentosFallidos)
        }
    }

    @Test
    fun buscarPorIdEncuentraUnaCuentaSemillaPorSuId() {
        runBlocking {
            val repo = abrirRepositorio()

            val acopiador = repo.buscarPorId("A-01")

            assertNotNull(acopiador)
            assertEquals("jmamani", acopiador.nombreUsuario)
        }
    }

    @Test
    fun guardarUsuarioRemotoInsertaUnUsuarioNuevoConAutenticadoRemotamenteEnTrue() {
        runBlocking {
            val repo = abrirRepositorio()
            val usuarioRemoto = Usuario(
                id = "SRV-UUID-001",
                nombreUsuario = "nquispe",
                contrasena = PasswordHasher.hash("ClaveDelServidor2026"),
                rol = RolUsuario.ACOPIADOR,
                nombreCompleto = "Nemesio Quispe",
                centroAcopioId = "CA-003",
                autenticadoRemotamente = true,
            )

            repo.guardarUsuarioRemoto(usuarioRemoto)

            val guardado = repo.buscarPorId("SRV-UUID-001")
            assertNotNull(guardado)
            assertEquals("Nemesio Quispe", guardado.nombreCompleto)
            assertEquals(true, guardado.autenticadoRemotamente)
        }
    }

    @Test
    fun guardarUsuarioRemotoSobreescribeUnUsuarioExistenteConElMismoId() {
        runBlocking {
            val repo = abrirRepositorio()
            val actualizado = Usuario(
                id = "A-01",
                nombreUsuario = "jmamani",
                contrasena = ContrasenaHash(hash = "otro-hash", sal = "otra-sal"),
                rol = RolUsuario.ACOPIADOR,
                nombreCompleto = "Juan Mamani Actualizado",
                centroAcopioId = "CA-001",
                autenticadoRemotamente = true,
            )

            repo.guardarUsuarioRemoto(actualizado)

            val guardado = repo.buscarPorId("A-01")
            assertNotNull(guardado)
            assertEquals("Juan Mamani Actualizado", guardado.nombreCompleto)
            assertEquals("CA-001", guardado.centroAcopioId)
            assertEquals(true, guardado.autenticadoRemotamente)
        }
    }
}
