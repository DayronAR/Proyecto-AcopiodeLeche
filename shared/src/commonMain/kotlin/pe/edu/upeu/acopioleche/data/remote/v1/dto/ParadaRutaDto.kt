package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ParadaRutaDto(
    val id: String,
    val orden: Int,
    @SerialName("proveedor_id") val proveedorId: String,
    @SerialName("estado_parada") val estadoParada: String,
    // null en paradas cuyo proveedor no tiene ubicación registrada, o en rutas creadas antes de
    // la Fase 3 del backend original (ver docs/api-contrato.md).
    val ubicacion: UbicacionParadaDto? = null,
)
