package pe.edu.upeu.acopioleche.domain.model

data class CentroAcopio(
    val id: String,
    val nombre: String,
    val ubicacion: String,
    val capacidadLitrosDia: Double,
    val activo: Boolean,
    val capacidadTanqueLitros: Double,
    val tipoCentro: TipoCentroAcopio = TipoCentroAcopio.CENTRO_SECTOR,
    // EXTENSIÓN — solo viene del servidor (bajada, docs/api-contrato.md); opcional porque ningún
    // centro creado antes de esa fase del backend tiene coordenadas.
    val latitud: Double? = null,
    val longitud: Double? = null,
)
