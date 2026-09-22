package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RutaRemotaDto(
    val id: String,
    val nombre: String,
    @SerialName("acopiador_id") val acopiadorId: String,
    @SerialName("centro_sector_id") val centroSectorId: String,
    val fecha: String,
    val estado: String,
    @SerialName("volumen_descargado_litros") val volumenDescargadoLitros: String? = null,
    @SerialName("fecha_hora_cierre") val fechaHoraCierre: String? = null,
    @SerialName("actualizado_en") val actualizadoEn: String,
    val paradas: List<ParadaRutaDto> = emptyList(),
)
