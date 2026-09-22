package pe.edu.upeu.acopioleche.domain.service

/**
 * Resultado de interpretar el texto reconocido (OCR) de un ticket de lactoescan. Cada campo
 * queda `null` si el parser no encontró un valor para él con confianza razonable — el usuario
 * revisa y completa/corrige a mano en la pantalla de confirmación antes de guardar (ver
 * `RegistrarAnalisisViewModel.aplicarLecturaOcr`), así que un parseo imperfecto no bloquea el
 * flujo, solo pide más revisión manual para esos campos.
 */
data class LecturaLactoescanOcrResultado(
    val densidad: Double? = null,
    val grasa: Double? = null,
    val proteina: Double? = null,
    val lactosa: Double? = null,
    val temperatura: Double? = null,
    val ph: Double? = null,
    val porcentajeAguaAnadida: Double? = null,
) {
    val camposEncontrados: Int
        get() = listOfNotNull(densidad, grasa, proteina, lactosa, temperatura, ph, porcentajeAguaAnadida).size
}

/**
 * TODO: no hay una muestra real del ticket que imprime el lactoescan de planta — estos patrones
 * son un best-effort genérico ("etiqueta: número" en la misma línea, con o sin acentos/mayúsculas)
 * pensado para reconocer variantes razonables de las etiquetas en español. Hay que ajustarlos con
 * un ticket real antes de confiar en el auto-llenado sin revisión humana; mientras tanto, la
 * pantalla de confirmación es la red de seguridad (RF-29).
 */
object LecturaLactoescanOcrParser {

    private data class Campo(
        val palabrasClave: List<String>,
        val asignar: (LecturaLactoescanOcrResultado, Double) -> LecturaLactoescanOcrResultado,
    )

    private val CAMPOS = listOf(
        Campo(listOf("densidad", "dens.")) { r, v -> r.copy(densidad = v) },
        Campo(listOf("grasa", "fat")) { r, v -> r.copy(grasa = v) },
        Campo(listOf("proteina", "prot.", "prot ")) { r, v -> r.copy(proteina = v) },
        Campo(listOf("lactosa", "lact.")) { r, v -> r.copy(lactosa = v) },
        Campo(listOf("temperatura", "temp.", "temp ")) { r, v -> r.copy(temperatura = v) },
        Campo(listOf("ph")) { r, v -> r.copy(ph = v) },
        Campo(listOf("agua anadida", "% agua", "agua libre", "adulteracion")) { r, v -> r.copy(porcentajeAguaAnadida = v) },
    )

    private val NUMERO_REGEX = Regex("""-?\d+(?:[.,]\d+)?""")

    fun parsear(textoOcr: String): LecturaLactoescanOcrResultado {
        var resultado = LecturaLactoescanOcrResultado()
        val camposPendientes = CAMPOS.toMutableList()

        for (lineaOriginal in textoOcr.lines()) {
            if (camposPendientes.isEmpty()) break
            val lineaNormalizada = normalizar(lineaOriginal)

            val campo = camposPendientes.firstOrNull { c -> c.palabrasClave.any { lineaNormalizada.contains(it) } } ?: continue
            val finClave = campo.palabrasClave
                .mapNotNull { clave -> lineaNormalizada.indexOf(clave).takeIf { it >= 0 }?.plus(clave.length) }
                .minOrNull() ?: continue

            val resto = lineaOriginal.substring(finClave.coerceAtMost(lineaOriginal.length))
            val numero = NUMERO_REGEX.find(resto)?.value?.replace(',', '.')?.toDoubleOrNull() ?: continue

            resultado = campo.asignar(resultado, numero)
            camposPendientes.remove(campo)
        }

        return resultado
    }

    private fun normalizar(texto: String): String {
        val sinAcentos = mapOf('á' to 'a', 'é' to 'e', 'í' to 'i', 'ó' to 'o', 'ú' to 'u', 'ñ' to 'n')
        return texto.lowercase().map { sinAcentos[it] ?: it }.joinToString("")
    }
}
