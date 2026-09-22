package pe.edu.upeu.acopioleche.data.remote.v1

/**
 * Resultado de fallo de una llamada a `/api/v1` (`docs/api-contrato.md`). Nunca se propaga como
 * excepción: cada método de [AuthApiV1]/[SyncApiV1] devuelve [ResultadoRed], nunca lanza.
 */
sealed interface ErrorRed {
    /** No se pudo siquiera contactar al servidor: sin señal, DNS, timeout de conexión. */
    data object SinConexion : ErrorRed

    /** 401 — sin token, token inválido o revocado. */
    data object NoAutenticado : ErrorRed

    /** 403 — autenticado, pero el rol de la cuenta no tiene acceso a este endpoint. */
    data class SinPermiso(val mensaje: String) : ErrorRed

    /** 422 — validación de los datos enviados, con el detalle campo por campo del backend. */
    data class DatosInvalidos(val mensaje: String, val errores: Map<String, List<String>> = emptyMap()) : ErrorRed

    /** 423 — cuenta bloqueada por intentos fallidos (RF-01, solo en `/auth/login`). */
    data class CuentaBloqueada(val mensaje: String, val minutosRestantes: Int) : ErrorRed

    /** Cualquier otro código (5xx, 429, etc.): error del servidor, no de los datos enviados. */
    data class ErrorServidor(val codigoHttp: Int, val mensaje: String) : ErrorRed
}
