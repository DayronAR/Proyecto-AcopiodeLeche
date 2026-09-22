package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.Serializable

@Serializable
data class LoginRequestDto(
    val usuario: String,
    val contrasena: String,
    val dispositivo: String,
)
