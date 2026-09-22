package pe.edu.upeu.acopioleche.data.remote.v1.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Envelope estándar de error de `/api/v1` (`docs/api-contrato.md`, "Convenciones generales"):
 * `{"message": "..."}` para aborts, `{"message": "...", "errors": {...}}` para 422, y
 * `minutos_restantes` extra solo en el 423 de `/auth/login`.
 */
@Serializable
internal data class ErrorLaravelV1Dto(
    val message: String? = null,
    val errors: Map<String, List<String>>? = null,
    @SerialName("minutos_restantes") val minutosRestantes: Int? = null,
)
