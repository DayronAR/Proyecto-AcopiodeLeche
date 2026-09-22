package pe.edu.upeu.acopioleche.data.fake

import pe.edu.upeu.acopioleche.data.auth.SesionToken
import pe.edu.upeu.acopioleche.data.auth.TokenStorage

/** En memoria, solo para tests — nunca cifra nada (ver `AndroidTokenStorage`/`DesktopTokenStorage`). */
class FakeTokenStorage : TokenStorage {

    private var guardado: SesionToken? = null

    override fun guardar(usuarioId: String, token: String) {
        guardado = SesionToken(usuarioId = usuarioId, token = token)
    }

    override fun leer(): SesionToken? = guardado

    override fun limpiar() {
        guardado = null
    }
}
