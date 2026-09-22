package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PrecioTemporadaRemotoDto(
    val id: String,
    @SerialName("nombre_temporada") val nombreTemporada: String,
    @SerialName("fecha_inicio") val fechaInicio: String,
    @SerialName("fecha_fin") val fechaFin: String,
    @SerialName("precio_por_litro") val precioPorLitro: String,
    @SerialName("actualizado_en") val actualizadoEn: String,
)
