package pe.edu.upeu.acopioleche.domain.model

/**
 * Resultado de un intento de inicio de sesión (RF-01). `CredencialesInvalidas` cubre tanto
 * usuario/contraseña incorrectos como un rol seleccionado que no corresponde a la cuenta: no se
 * distingue a propósito, para no revelar a un atacante cuál de los tres campos falló.
 *
 * [RequiereConexion] y [ErrorDeRed] son propios del login remoto (Fase 2, `docs/api-contrato.md`):
 * el primer login de un usuario en un dispositivo exige internet — sin sesión previa cacheada
 * localmente, no hay contra qué validar la contraseña sin conexión.
 */
sealed interface ResultadoLogin {
    data class Exitoso(
        val sesion: SesionActiva,
    ) : ResultadoLogin

    data object CredencialesInvalidas : ResultadoLogin

    data class CuentaBloqueada(
        val minutosRestantes: Int,
    ) : ResultadoLogin

    /** Sin conexión y este usuario nunca inició sesión con éxito antes en este dispositivo. */
    data object RequiereConexion : ResultadoLogin

    /** El servidor respondió pero con un error ajeno a las credenciales (422/5xx/429). */
    data class ErrorDeRed(
        val mensaje: String,
    ) : ResultadoLogin
}
