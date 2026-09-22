package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.Serializable

@Serializable
data class UbicacionParadaDto(
    val id: String,
    val nombre: String,
    val latitud: String,
    val longitud: String,
    val referencia: String? = null,
)
