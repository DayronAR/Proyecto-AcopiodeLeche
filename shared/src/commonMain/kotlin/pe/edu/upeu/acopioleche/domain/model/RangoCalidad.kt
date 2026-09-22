package pe.edu.upeu.acopioleche.domain.model

/**
 * Rango fisicoquímico permitido para un [ParametroCalidad], tal como lo define el catálogo
 * global del servidor (`rangos_calidad` en `docs/api-contrato.md`) — ya no una constante fija en
 * el cliente (ver [pe.edu.upeu.acopioleche.domain.service.ReglasNegocio.rangosCalidad]).
 */
data class RangoCalidad(
    val id: String,
    val parametro: ParametroCalidad,
    val rangoMin: Double,
    val rangoMax: Double,
)
