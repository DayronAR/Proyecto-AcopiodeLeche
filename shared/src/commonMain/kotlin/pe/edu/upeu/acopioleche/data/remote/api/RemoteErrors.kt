package pe.edu.upeu.acopioleche.data.remote.api

import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable

/**
 * Un 4xx/5xx del backend Laravel (típicamente un 422 de validación) con su formato de error
 * estándar `{"message": "...", "errors": {"campo": ["..."]}}`. `message` ya es apto para
 * mostrarlo al usuario o loguearlo tal cual; `errores` trae el detalle campo por campo cuando el
 * backend lo manda.
 *
 * `codigoHttp` distingue error de cliente (4xx: datos inválidos, conflicto, violación de FK — la
 * entrega en sí está mal, reintentarla tal cual nunca la arregla) de error de servidor/red (5xx,
 * timeout, sin conexión — sí vale la pena reintentar más tarde). Ver
 * `EntregaSyncManager`/`ProveedorSyncManager` para cómo cada uno usa esta distinción.
 */
class ValidacionRemotaException(
    message: String,
    val codigoHttp: Int,
    val errores: Map<String, List<String>> = emptyMap(),
) : Exception(message) {
    val esErrorDeCliente: Boolean get() = codigoHttp in 400..499
}

@Serializable
internal data class ErrorLaravelDto(
    val message: String? = null,
    val errors: Map<String, List<String>>? = null,
)

/**
 * Ktor nunca lanza por su cuenta ante un 4xx/5xx (`HttpClientFactory` configura
 * `expectSuccess = false`), así que cada método de cada `*Api` revisa el status code a mano
 * antes de deserializar la respuesta esperada — si no, un 422 de validación intentaría
 * deserializarse igual como el DTO esperado y reventaría con un error de parseo genérico en vez
 * de propagar el mensaje real de validación.
 */
internal suspend fun lanzarSiEsError(respuesta: HttpResponse) {
    if (respuesta.status.isSuccess()) return

    val error = runCatching { respuesta.body<ErrorLaravelDto>() }.getOrNull()
    throw ValidacionRemotaException(
        message = error?.message ?: "Error del servidor (${respuesta.status.value})",
        codigoHttp = respuesta.status.value,
        errores = error?.errors ?: emptyMap(),
    )
}
