package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RangoCalidadRemotoDto(
    val id: String,
    val parametro: String,
    @SerialName("rango_min") val rangoMin: String,
    @SerialName("rango_max") val rangoMax: String,
    @SerialName("actualizado_en") val actualizadoEn: String,
)
