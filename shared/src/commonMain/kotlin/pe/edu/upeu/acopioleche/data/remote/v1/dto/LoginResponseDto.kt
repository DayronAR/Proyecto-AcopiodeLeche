package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LoginResponseDto(
    val token: String,
    @SerialName("token_type") val tokenType: String,
    val usuario: UsuarioRemotoDto,
)
