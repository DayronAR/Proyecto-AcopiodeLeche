package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProveedorRemotoDto(
    val id: String,
    val nombre: String,
    val documento: String,
    val telefono: String,
    val sector: String,
    @SerialName("entrega_directa_en_planta") val entregaDirectaEnPlanta: Boolean,
    @SerialName("numero_vacas") val numeroVacas: Int,
    val calificacion: String,
    val activo: Boolean,
    @SerialName("actualizado_en") val actualizadoEn: String,
)
