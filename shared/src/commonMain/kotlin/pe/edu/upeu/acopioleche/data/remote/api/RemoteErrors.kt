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
 * `codigoHttp` distingue error de cliente (4xx: datos inválidos, conflicto, violación de FK — el
 * registro en sí está mal, reintentarlo tal cual nunca lo arregla) de error de servidor/red (5xx,
 * timeout, sin conexión — sí vale la pena reintentar más tarde). [esErrorDeDatos] afina esa
 * distinción para el caso de una ruta que no existe en el servidor desplegado (404 sin `errores`)
 * o un verbo no soportado (405): ver `EntregaSyncManager` para cómo la usa — `ProveedorSyncManager`
 * no la usa hoy (no atrapa `ValidacionRemotaException` por ítem, cualquier error aborta el ciclo
 * completo).
 */
class ValidacionRemotaException(
    message: String,
    val codigoHttp: Int,
    val errores: Map<String, List<String>> = emptyMap(),
) : Exception(message) {
    val esErrorDeCliente: Boolean get() = codigoHttp in 400..499

    /**
     * Mismo criterio que [esErrorDeCliente] salvo dos excepciones explícitas: false para 405
     * (verbo no soportado por la ruta, siempre) y para 404 sin `errores` (Laravel no tiene body de
     * validación estándar para una ruta que no existe) — ambos son errores TRANSITORIOS de
     * versión de servidor, no del contenido enviado: el llamador debe tratarlos como si fuera un
     * 5xx (dejar pendiente, reintentar en el siguiente ciclo), no como un error permanente de este
     * registro puntual. Cualquier otro 4xx (422, 409, 400...) se sigue tratando como antes, tenga
     * o no `errores` poblado — un 404 CON `errores` (edge case) también cuenta como dato, no
     * transitorio.
     */
    val esErrorDeDatos: Boolean
        get() = when (codigoHttp) {
            405 -> false
            404 -> errores.isNotEmpty()
            else -> esErrorDeCliente
        }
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
