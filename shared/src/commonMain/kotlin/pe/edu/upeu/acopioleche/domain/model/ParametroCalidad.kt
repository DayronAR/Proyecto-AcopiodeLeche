package pe.edu.upeu.acopioleche.domain.model

/**
 * Parámetro fisicoquímico de un [RangoCalidad]. Mismos 6 valores que
 * [pe.edu.upeu.acopioleche.domain.service.RangosCalidad] y que el catálogo `parametro` del
 * contrato de bajada (`docs/api-contrato.md`).
 */
enum class ParametroCalidad {
    DENSIDAD,
    GRASA,
    PROTEINA,
    LACTOSA,
    TEMPERATURA,
    PH,
}
