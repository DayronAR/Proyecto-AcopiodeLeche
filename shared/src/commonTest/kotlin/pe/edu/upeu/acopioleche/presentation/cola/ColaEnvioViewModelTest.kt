package pe.edu.upeu.acopioleche.presentation.cola

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import pe.edu.upeu.acopioleche.data.fake.FakeEntregaRepository
import pe.edu.upeu.acopioleche.data.fake.FakeProveedorRepository
import pe.edu.upeu.acopioleche.data.sync.ResultadoSincronizacion
import pe.edu.upeu.acopioleche.data.sync.SincronizadorDeEntidad
import pe.edu.upeu.acopioleche.data.sync.SyncCoordinator
import pe.edu.upeu.acopioleche.domain.model.Entrega
import pe.edu.upeu.acopioleche.domain.model.EstadoEntrega
import pe.edu.upeu.acopioleche.domain.model.Turno

/**
 * Desde este commit `ColaEnvioViewModel` ya no simula el envío de Entrega por su cuenta: todo
 * pasa por [SyncCoordinator], igual que Proveedor. Cubre lo que antes solo probaba la ausencia
 * de tests: que el outbox muestra el error de sincronización visible, y que `onSincronizarClick`
 * suma lo que reporte cada sincronizador real, sin ningún caso especial para Entrega.
 */
class ColaEnvioViewModelTest {

    private class SincronizadorFake(
        override val nombreEntidad: String,
        private val resultado: ResultadoSincronizacion,
    ) : SincronizadorDeEntidad {
        var vecesLlamado = 0
            private set

        override suspend fun sincronizar(): ResultadoSincronizacion {
            vecesLlamado++
            return resultado
        }
    }

    private fun entrega(id: String, estado: EstadoEntrega = EstadoEntrega.Pendiente) = Entrega(
        id = id,
        proveedorId = "P-014",
        acopiadorId = "A-01",
        centroAcopioId = "CA-002",
        fecha = LocalDate(2026, 9, 5),
        turno = Turno.MANANA,
        volumenLitros = 20.0,
        estado = estado,
        cantidadPorongos = 1,
    )

    @Test
    fun `una entrega con error de sincronizacion aparece como no sincronizada, con el motivo visible en el outbox`() = runBlocking {
        val entregaRepo = FakeEntregaRepository()
        entregaRepo.registrar(entrega("E-ERR"))
        entregaRepo.marcarErrorSincronizacion("E-ERR", "El centro de acopio no existe")

        val viewModel = ColaEnvioViewModel(
            scope = CoroutineScope(Dispatchers.Unconfined),
            entregaRepository = entregaRepo,
            proveedorRepository = FakeProveedorRepository(),
            syncCoordinator = SyncCoordinator(sincronizadores = emptyList()),
        )

        val fila = viewModel.uiState.value.outbox.single { it.id == "E-ERR" }
        assertEquals(false, fila.sincronizada)
        assertEquals("El centro de acopio no existe", fila.motivoError)
    }

    @Test
    fun `una entrega sin error ni pendiente no muestra motivoError`() = runBlocking {
        val entregaRepo = FakeEntregaRepository()
        entregaRepo.registrar(entrega("E-OK"))
        entregaRepo.marcarSincronizada("E-OK")

        val viewModel = ColaEnvioViewModel(
            scope = CoroutineScope(Dispatchers.Unconfined),
            entregaRepository = entregaRepo,
            proveedorRepository = FakeProveedorRepository(),
            syncCoordinator = SyncCoordinator(sincronizadores = emptyList()),
        )

        val fila = viewModel.uiState.value.outbox.single { it.id == "E-OK" }
        assertEquals(true, fila.sincronizada)
        assertEquals(null, fila.motivoError)
    }

    @Test
    fun `onReintentarClick limpia el error y la fila vuelve a pendiente sin error, lista para el proximo ciclo`() = runBlocking {
        val entregaRepo = FakeEntregaRepository()
        entregaRepo.registrar(entrega("E-ERR"))
        entregaRepo.marcarErrorSincronizacion("E-ERR", "El centro de acopio no existe")

        val viewModel = ColaEnvioViewModel(
            scope = CoroutineScope(Dispatchers.Unconfined),
            entregaRepository = entregaRepo,
            proveedorRepository = FakeProveedorRepository(),
            syncCoordinator = SyncCoordinator(sincronizadores = emptyList()),
        )

        viewModel.onReintentarClick("E-ERR")

        val fila = viewModel.uiState.value.outbox.single { it.id == "E-ERR" }
        assertEquals(null, fila.motivoError)
        assertEquals(false, fila.sincronizada, "vuelve a pendiente, no se marca sincronizada por reintentar")
    }

    @Test
    fun `onSincronizarClick suma los enviados de todos los sincronizadores, sin caso especial para Entrega`() = runBlocking {
        val entregaRepo = FakeEntregaRepository()
        entregaRepo.registrar(entrega("E-1"))

        val sincProveedor = SincronizadorFake("Proveedor", ResultadoSincronizacion(entidad = "Proveedor", enviados = 2))
        val sincEntrega = SincronizadorFake("Entrega", ResultadoSincronizacion(entidad = "Entrega", enviados = 3))

        val viewModel = ColaEnvioViewModel(
            scope = CoroutineScope(Dispatchers.Unconfined),
            entregaRepository = entregaRepo,
            proveedorRepository = FakeProveedorRepository(),
            syncCoordinator = SyncCoordinator(sincronizadores = listOf(sincProveedor, sincEntrega)),
        )

        viewModel.onSincronizarClick()

        assertEquals(1, sincProveedor.vecesLlamado)
        assertEquals(1, sincEntrega.vecesLlamado)
        assertEquals("5 registro(s) enviados al servidor", viewModel.uiState.value.ultimoMensaje)
    }

    @Test
    fun `onSincronizarClick muestra el error cuando algun sincronizador falla`() = runBlocking {
        val entregaRepo = FakeEntregaRepository()
        entregaRepo.registrar(entrega("E-1"))

        val sincEntrega = SincronizadorFake(
            "Entrega",
            ResultadoSincronizacion(entidad = "Entrega", enviados = 0, error = "Sin conexión con el servidor"),
        )

        val viewModel = ColaEnvioViewModel(
            scope = CoroutineScope(Dispatchers.Unconfined),
            entregaRepository = entregaRepo,
            proveedorRepository = FakeProveedorRepository(),
            syncCoordinator = SyncCoordinator(sincronizadores = listOf(sincEntrega)),
        )

        viewModel.onSincronizarClick()

        val mensaje = viewModel.uiState.value.ultimoMensaje
        assertTrue(mensaje != null && mensaje.contains("Sin conexión con el servidor todavía"))
    }
}
