package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CentroAcopioRemotoDto(
    val id: String,
    val nombre: String,
    val ubicacion: String,
    val latitud: String,
    val longitud: String,
    @SerialName("capacidad_litros_dia") val capacidadLitrosDia: String,
    @SerialName("capacidad_tanque_litros") val capacidadTanqueLitros: String,
    @SerialName("tipo_centro") val tipoCentro: String,
    val activo: Boolean,
    @SerialName("actualizado_en") val actualizadoEn: String,
)
