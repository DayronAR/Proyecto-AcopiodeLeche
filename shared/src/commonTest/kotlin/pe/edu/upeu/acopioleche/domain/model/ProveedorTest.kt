package pe.edu.upeu.acopioleche.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class ProveedorTest {

    private fun proveedorBase(latitud: Double? = null, longitud: Double? = null) = Proveedor(
        id = "P-014",
        nombre = "Rosa Quispe Mamani",
        documento = "41028573",
        telefono = "951034221",
        sector = Sector.NORTE,
        entregaDirectaEnPlanta = false,
        numeroVacas = 9,
        calificacion = CalificacionProveedor.A,
        latitud = latitud,
        longitud = longitud,
    )

    @Test
    fun `latitud y longitud son nulas por defecto`() {
        val proveedor = proveedorBase()

        assertNull(proveedor.latitud)
        assertNull(proveedor.longitud)
    }

    @Test
    fun `un proveedor con ubicacion conserva latitud y longitud`() {
        val proveedor = proveedorBase(latitud = -15.75, longitud = -69.95)

        assertEquals(expected = -15.75, actual = proveedor.latitud)
        assertEquals(expected = -69.95, actual = proveedor.longitud)
    }

    @Test
    fun `dos proveedores con distinta ubicacion no son iguales`() {
        val sinUbicacion = proveedorBase()
        val conUbicacion = sinUbicacion.copy(latitud = -15.75, longitud = -69.95)

        assertNotEquals(illegal = sinUbicacion, actual = conUbicacion)
    }

    @Test
    fun `cambiar la ubicacion no afecta el resto de los datos del proveedor`() {
        val proveedor = proveedorBase()
        val conUbicacion = proveedor.copy(latitud = -15.75, longitud = -69.95)

        assertEquals(expected = proveedor.nombre, actual = conUbicacion.nombre)
        assertEquals(expected = proveedor.documento, actual = conUbicacion.documento)
        assertEquals(expected = proveedor.activo, actual = conUbicacion.activo)
    }
}
