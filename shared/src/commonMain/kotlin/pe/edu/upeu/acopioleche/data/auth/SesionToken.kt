package pe.edu.upeu.acopioleche.data.auth

/** Lo que persiste [TokenStorage]: el token Bearer vigente y a qué usuario pertenece. */
data class SesionToken(
    val usuarioId: String,
    val token: String,
)
