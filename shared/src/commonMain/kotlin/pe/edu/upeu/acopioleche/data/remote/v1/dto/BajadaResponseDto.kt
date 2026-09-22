package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BajadaResponseDto(
    @SerialName("servidor_hasta") val servidorHasta: String,
    val rutas: List<RutaRemotaDto> = emptyList(),
    val proveedores: List<ProveedorRemotoDto> = emptyList(),
    @SerialName("centros_acopio") val centrosAcopio: List<CentroAcopioRemotoDto> = emptyList(),
    @SerialName("precios_temporada") val preciosTemporada: List<PrecioTemporadaRemotoDto> = emptyList(),
    @SerialName("rangos_calidad") val rangosCalidad: List<RangoCalidadRemotoDto> = emptyList(),
)
