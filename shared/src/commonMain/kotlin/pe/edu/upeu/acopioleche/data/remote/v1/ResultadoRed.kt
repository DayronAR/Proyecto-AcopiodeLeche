package pe.edu.upeu.acopioleche.data.remote.v1

/** Resultado de una llamada a `/api/v1`: éxito con el cuerpo ya deserializado, o [ErrorRed]. */
sealed interface ResultadoRed<out T> {
    data class Exito<T>(val datos: T) : ResultadoRed<T>

    data class Fallo(val error: ErrorRed) : ResultadoRed<Nothing>
}
