package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Espejo del objeto `usuario` de `POST /auth/login` (`docs/api-contrato.md`). `acopiadorId` viaja
 * pero todavía no se usa en el cliente (ver nota del contrato: "para cuando el cliente se
 * actualice") — se conserva en el DTO para no perderlo, aunque el mapper no lo consuma todavía.
 */
@Serializable
data class UsuarioRemotoDto(
    val id: String,
    @SerialName("nombre_usuario") val nombreUsuario: String,
    @SerialName("nombre_completo") val nombreCompleto: String,
    val rol: String,
    @SerialName("acopiador_id") val acopiadorId: String? = null,
    @SerialName("centro_acopio_id") val centroAcopioId: String? = null,
    @SerialName("proveedor_id") val proveedorId: String? = null,
)
