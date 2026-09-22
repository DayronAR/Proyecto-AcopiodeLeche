package pe.edu.upeu.acopioleche.presentation.entrega

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import pe.edu.upeu.acopioleche.data.fake.FakeProveedorRepository
import pe.edu.upeu.acopioleche.data.fake.FakeRutaRepository

/**
 * `SeleccionarProveedorViewModel` solo debe listar proveedores ACTIVOS que estén en la ruta del
 * día del acopiador (RF-15) — nunca el padrón completo. El síntoma reportado "Seleccionar
 * proveedor muestra 0" corresponde al caso, correcto por diseño, en que el acopiador no tiene
 * ninguna ruta asignada hoy: estos tests documentan cuándo ese "0" es esperado y cuándo sería un
 * defecto (ruta asignada pero el proveedor no aparece).
 */
class SeleccionarProveedorViewModelTest {

    @Test
    fun `lista solo los proveedores de la ruta del dia asignada al acopiador`() = runBlocking {
        val viewModel = SeleccionarProveedorViewModel(
            scope = CoroutineScope(Dispatchers.Unconfined),
            proveedorRepository = FakeProveedorRepository(),
            rutaRepository = FakeRutaRepository(),
            acopiadorId = "A-01",
        )

        val ids = viewModel.uiState.value.proveedores.map { it.id }.toSet()
        assertEquals(expected = setOf("P-027", "P-052", "P-041"), actual = ids)
    }

    @Test
    fun `un acopiador sin ruta asignada hoy ve 0 proveedores, no el padron completo`() = runBlocking {
        val viewModel = SeleccionarProveedorViewModel(
            scope = CoroutineScope(Dispatchers.Unconfined),
            proveedorRepository = FakeProveedorRepository(),
            rutaRepository = FakeRutaRepository(),
            acopiadorId = "A-SIN-RUTA",
        )

        assertTrue(viewModel.uiState.value.proveedores.isEmpty())
    }

    @Test
    fun `un proveedor retirado del padron no aparece aunque siga en la ruta del dia`() = runBlocking {
        val proveedorRepository = FakeProveedorRepository()
        val proveedorRetirado = proveedorRepository.observarProveedores().value.single { it.id == "P-027" }
        proveedorRepository.actualizar(proveedorRetirado.copy(activo = false))

        val viewModel = SeleccionarProveedorViewModel(
            scope = CoroutineScope(Dispatchers.Unconfined),
            proveedorRepository = proveedorRepository,
            rutaRepository = FakeRutaRepository(),
            acopiadorId = "A-01",
        )

        val ids = viewModel.uiState.value.proveedores.map { it.id }.toSet()
        assertEquals(expected = setOf("P-052", "P-041"), actual = ids)
    }
}
