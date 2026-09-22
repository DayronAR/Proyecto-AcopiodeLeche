package pe.edu.upeu.acopioleche.data.remote.v1

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import pe.edu.upeu.acopioleche.data.remote.v1.dto.LoginRequestDto
import pe.edu.upeu.acopioleche.data.remote.v1.dto.LoginResponseDto

/**
 * Cliente REST de los endpoints bajo `/api/v1/auth/` (`docs/api-contrato.md`, Fase 2). Igual que
 * [pe.edu.upeu.acopioleche.data.remote.api.ProveedorApi], es el único lugar que arma URLs/verbos
 * HTTP para autenticación remota — el resto de la app solo ve [ResultadoRed]/[ErrorRed].
 */
class AuthApiV1(
    private val client: HttpClient,
    private val baseUrl: () -> String = { NetworkConfigV1.baseUrl },
) {
    suspend fun login(usuario: String, contrasena: String, dispositivo: String): ResultadoRed<LoginResponseDto> =
        peticionRed {
            client.post("${baseUrl()}/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(LoginRequestDto(usuario = usuario, contrasena = contrasena, dispositivo = dispositivo))
            }
        }

    /**
     * No usa [peticionRed]/[comoResultadoRed] porque el cuerpo `{"message": "..."}` de un 200 no
     * le importa a ningún llamador (solo si el logout remoto se pudo hacer o no) — decodificarlo
     * como `Unit` no tiene un serializador razonable.
     */
    suspend fun logout(token: String): ResultadoRed<Unit> =
        try {
            val respuesta = client.post("${baseUrl()}/auth/logout") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
            if (respuesta.status.isSuccess()) ResultadoRed.Exito(Unit) else ResultadoRed.Fallo(respuesta.aErrorRed())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ResultadoRed.Fallo(ErrorRed.SinConexion)
        }
}
