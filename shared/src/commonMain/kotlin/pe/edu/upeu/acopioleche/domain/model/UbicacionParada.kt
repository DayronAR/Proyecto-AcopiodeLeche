package pe.edu.upeu.acopioleche.domain.model

/**
 * Ubicación geográfica de una [ParadaRuta], cuando el proveedor tiene una registrada (RF de
 * mapas). `null` en la parada cuando la ruta se creó antes de esa fase del backend — ver
 * `docs/api-contrato.md`, nota sobre `ubicacion_proveedor_id`.
 */
data class UbicacionParada(
    val id: String,
    val nombre: String,
    val latitud: Double,
    val longitud: Double,
    val referencia: String?,
)
