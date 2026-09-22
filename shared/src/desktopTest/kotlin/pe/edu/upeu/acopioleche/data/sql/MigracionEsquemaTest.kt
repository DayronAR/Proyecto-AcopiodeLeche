package pe.edu.upeu.acopioleche.data.sql

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import pe.edu.upeu.acopioleche.data.sqldelight.AcopioLecheDatabase

/**
 * Reproduce, sobre un archivo SQLite real (no `Schema.create()`, que arma directamente el
 * esquema final), el camino que sigue un dispositivo que instaló la app hace tiempo y nunca
 * cerró la aplicación desde entonces: base creada en el esquema versión 1 (antes de
 * `1.sqm`..`6.sqm`) con datos ya cargados, luego `Schema.migrate()` hasta la versión actual —
 * el mismo mecanismo que dispara `AndroidSqliteDriver` en `onUpgrade()` (ver
 * `AndroidDatabaseDriverFactory.kt`).
 *
 * Solo recrea las tablas que alguna migración modifica (`ProveedorEntity`, `EntregaEntity`,
 * `LiquidacionEntity`) y `UsuarioEntity` (no existía en v1, la crea `1.sqm`): son las únicas con
 * riesgo real de pérdida de datos en un ALTER. El resto de tablas nunca cambió de forma entre
 * `1.sqm` y `6.sqm`, así que no hay una migración que probar sobre ellas.
 */
class MigracionEsquemaTest {

    private val archivo = File.createTempFile("acopioleche-migracion-test-", ".db")
    private val url = "jdbc:sqlite:${archivo.absolutePath}"

    @AfterTest
    fun limpiar() {
        archivo.delete()
    }

    private fun crearEsquemaV1(driver: JdbcSqliteDriver) {
        driver.execute(
            null,
            """
            CREATE TABLE ProveedorEntity (
                id TEXT NOT NULL PRIMARY KEY,
                nombre TEXT NOT NULL,
                documento TEXT NOT NULL,
                telefono TEXT NOT NULL,
                sector TEXT NOT NULL,
                entregaDirectaEnPlanta INTEGER NOT NULL,
                numeroVacas INTEGER NOT NULL,
                calificacion TEXT NOT NULL,
                activo INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent(),
            0,
        )
        driver.execute(
            null,
            """
            CREATE TABLE EntregaEntity (
                id TEXT NOT NULL PRIMARY KEY,
                proveedorId TEXT NOT NULL,
                acopiadorId TEXT,
                centroAcopioId TEXT NOT NULL,
                fecha TEXT NOT NULL,
                turno TEXT NOT NULL,
                volumenLitros REAL NOT NULL,
                cantidadPorongos INTEGER NOT NULL,
                estadoTipo TEXT NOT NULL,
                estadoMotivoRechazo TEXT,
                estadoTransportistaId TEXT,
                estadoHoraSalida TEXT,
                estadoLiquidacionId TEXT,
                sincronizada INTEGER NOT NULL,
                volumenPlantaLitros REAL,
                estadoMotivoTexto TEXT,
                estadoCanceladaPor TEXT,
                estadoFechaHoraCancelacion TEXT
            )
            """.trimIndent(),
            0,
        )
        driver.execute(
            null,
            """
            CREATE TABLE LiquidacionEntity (
                id TEXT NOT NULL PRIMARY KEY,
                proveedorId TEXT NOT NULL,
                semanaInicio TEXT NOT NULL,
                litrosAceptados REAL NOT NULL,
                montoBruto REAL NOT NULL,
                montoFinal REAL NOT NULL,
                tieneSancionPendienteDeMonto INTEGER NOT NULL,
                fechaPago TEXT NOT NULL,
                generadaAutomaticamente INTEGER NOT NULL,
                UNIQUE (proveedorId, semanaInicio)
            )
            """.trimIndent(),
            0,
        )
        // UsuarioEntity todavía no existe en v1: la crea 1.sqm.

        driver.execute(
            null,
            """
            INSERT INTO ProveedorEntity(id, nombre, documento, telefono, sector, entregaDirectaEnPlanta, numeroVacas, calificacion, activo)
            VALUES ('P-V1', 'Proveedor Viejo', '12345678', '987654321', 'NORTE', 0, 5, 'A', 1)
            """.trimIndent(),
            0,
        )
        driver.execute(
            null,
            """
            INSERT INTO EntregaEntity(id, proveedorId, acopiadorId, centroAcopioId, fecha, turno, volumenLitros, cantidadPorongos, estadoTipo, sincronizada)
            VALUES ('E-V1', 'P-V1', 'AC-1', 'CA-1', '2026-01-05', 'MANANA', 50.0, 5, 'ACEPTADA', 1)
            """.trimIndent(),
            0,
        )
        driver.execute(
            null,
            """
            INSERT INTO LiquidacionEntity(id, proveedorId, semanaInicio, litrosAceptados, montoBruto, montoFinal, tieneSancionPendienteDeMonto, fechaPago, generadaAutomaticamente)
            VALUES ('LIQ-V1', 'P-V1', '2026-01-01', 300.0, 510.0, 510.0, 0, '2026-01-09', 1)
            """.trimIndent(),
            0,
        )

        driver.execute(null, "PRAGMA user_version = 1", 0)
    }

    @Test
    fun `migrar desde v1 hasta la version actual conserva los datos y no rompe el esquema nuevo`() {
        val driver = JdbcSqliteDriver(url)
        crearEsquemaV1(driver)

        AcopioLecheDatabase.Schema.migrate(driver, oldVersion = 1, newVersion = AcopioLecheDatabase.Schema.version)
        val database = AcopioLecheDatabase(driver)

        val proveedor = database.proveedorQueries.selectTodos().executeAsList().single()
        assertEquals(expected = "P-V1", actual = proveedor.id)
        assertEquals(expected = "Proveedor Viejo", actual = proveedor.nombre)
        // Columnas agregadas por 1.sqm/5.sqm/6.sqm: valores por defecto, nada inventado.
        assertEquals(expected = 0L, actual = proveedor.synced)
        assertNull(proveedor.pendingAction)
        assertEquals(expected = "", actual = proveedor.updatedAt)
        assertEquals(expected = 0L, actual = proveedor.deleted)
        assertNull(proveedor.errorSincronizacion)
        assertNull(proveedor.latitud)
        assertNull(proveedor.longitud)

        val entrega = database.entregaQueries.selectTodas().executeAsList().single()
        assertEquals(expected = "E-V1", actual = entrega.id)
        assertEquals(expected = 50.0, actual = entrega.volumenLitros)
        // Columna agregada por 4.sqm.
        assertNull(entrega.errorSincronizacion)

        val liquidacion = database.liquidacionQueries.selectTodas().executeAsList().single()
        assertEquals(expected = "LIQ-V1", actual = liquidacion.id)
        // Columna agregada por 3.sqm: DEFAULT 1.70 documentado en el propio archivo de migración.
        assertEquals(expected = 1.70, actual = liquidacion.precioPorLitroAplicado)

        // UsuarioEntity la crea 1.sqm: en un dispositivo migrado debe quedar utilizable, vacía.
        assertEquals(expected = 0L, actual = database.usuarioQueries.contarFilas().executeAsOne())
    }
}
