package pe.edu.upeu.acopioleche.domain.service

import kotlin.test.Test
import kotlin.test.assertEquals

class CoordenadasTest {

    @Test
    fun `redondea hacia abajo cuando el septimo decimal es menor a 5`() {
        assertEquals(expected = -15.756789, actual = redondearCoordenada(-15.756789449))
    }

    @Test
    fun `redondea hacia arriba cuando el septimo decimal es 5 o mayor`() {
        assertEquals(expected = 69.123457, actual = redondearCoordenada(69.123456789))
    }

    @Test
    fun `un valor que ya tiene 6 decimales no cambia`() {
        assertEquals(expected = -15.75, actual = redondearCoordenada(-15.75))
        assertEquals(expected = 12.345678, actual = redondearCoordenada(12.345678))
    }

    @Test
    fun `redondear es idempotente`() {
        val unaVez = redondearCoordenada(-69.951234567)
        assertEquals(expected = unaVez, actual = redondearCoordenada(unaVez))
    }
}
