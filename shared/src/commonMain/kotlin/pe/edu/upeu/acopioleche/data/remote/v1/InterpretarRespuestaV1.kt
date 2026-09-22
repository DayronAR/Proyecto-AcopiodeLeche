package pe.edu.upeu.acopioleche.data.remote.v1

import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import pe.edu.upeu.acopioleche.data.remote.v1.dto.ErrorLaravelV1Dto

/**
 * Traduce un [HttpResponse] de error a [ErrorRed] usando el envelope estándar de `/api/v1` (ver
 * [ErrorLaravelV1Dto]). No se usa para respuestas exitosas.
 */
internal suspend fun HttpResponse.aErrorRed(): ErrorRed {
    val error = runCatching { body<ErrorLaravelV1Dto>() }.getOrNull()
    val mensaje = error?.message ?: "Error del servidor (${status.value})"
    return when (status.value) {
        401 -> ErrorRed.NoAutenticado
        403 -> ErrorRed.SinPermiso(mensaje)
        422 -> ErrorRed.DatosInvalidos(mensaje, error?.errors ?: emptyMap())
        423 -> ErrorRed.CuentaBloqueada(mensaje, error?.minutosRestantes ?: 0)
        else -> ErrorRed.ErrorServidor(status.value, mensaje)
    }
}

/** Éxito -> decodifica el body como [T]; error -> [ErrorRed] vía [aErrorRed]. */
internal suspend inline fun <reified T> HttpResponse.comoResultadoRed(): ResultadoRed<T> =
    if (status.isSuccess()) ResultadoRed.Exito(body()) else ResultadoRed.Fallo(aErrorRed())

/**
 * Envuelve una llamada Ktor completa: cualquier excepción que no sea cancelación (sin señal, DNS,
 * timeout de conexión/petición — Ktor/CIO las representa como distintas subclases de
 * `IOException`/`HttpRequestTimeoutException`, nunca vale la pena distinguirlas acá) se traduce a
 * [ErrorRed.SinConexion] en vez de propagarse. Nunca se usa para decidir esto por el status code:
 * eso ya lo resuelve [comoResultadoRed].
 */
internal suspend inline fun <reified T> peticionRed(crossinline bloque: suspend () -> HttpResponse): ResultadoRed<T> =
    try {
        bloque().comoResultadoRed()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ResultadoRed.Fallo(ErrorRed.SinConexion)
    }
