package pe.edu.upeu.acopioleche.domain.service

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LecturaLactoescanOcrParserTest {

    @Test
    fun parseaLosSietesCamposDeUnTicketBienFormado() {
        val texto = """
            LACTOSCAN MCC
            Fecha: 21/09/2026
            Densidad: 1.031
            Grasa: 3.5 %
            Proteina: 3.2 %
            Lactosa: 4.6 %
            Temperatura: 4.0 C
            pH: 6.6
            Agua Anadida: 0.0 %
        """.trimIndent()

        val resultado = LecturaLactoescanOcrParser.parsear(texto)

        assertEquals(1.031, resultado.densidad)
        assertEquals(3.5, resultado.grasa)
        assertEquals(3.2, resultado.proteina)
        assertEquals(4.6, resultado.lactosa)
        assertEquals(4.0, resultado.temperatura)
        assertEquals(6.6, resultado.ph)
        assertEquals(0.0, resultado.porcentajeAguaAnadida)
        assertEquals(7, resultado.camposEncontrados)
    }

    @Test
    fun reconoceEtiquetasConAcentosYMinusculas() {
        val texto = """
            densidad 1.029
            PROTEÍNA 3.0
        """.trimIndent()

        val resultado = LecturaLactoescanOcrParser.parsear(texto)

        assertEquals(1.029, resultado.densidad)
        assertEquals(3.0, resultado.proteina)
    }

    @Test
    fun camposNoEncontradosQuedanNulosEnVezDeFallar() {
        val texto = "Texto irreconocible sin ninguna etiqueta esperada"

        val resultado = LecturaLactoescanOcrParser.parsear(texto)

        assertNull(resultado.densidad)
        assertEquals(0, resultado.camposEncontrados)
    }

    @Test
    fun soportaComoDecimalYEtiquetaSinDosPuntos() {
        val texto = "Lactosa 4,6 %"

        val resultado = LecturaLactoescanOcrParser.parsear(texto)

        assertEquals(4.6, resultado.lactosa)
    }
}
