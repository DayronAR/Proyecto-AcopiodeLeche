package pe.edu.upeu.acopioleche.data.auth

/**
 * Almacenamiento cifrado del token de sesión (RNF-02 aplicado a Fase 2: "no en texto plano").
 * Cada plataforma implementa esto con su propio mecanismo (`AndroidTokenStorage` usa
 * `EncryptedSharedPreferences`/Keystore; `DesktopTokenStorage`, un archivo cifrado local) —
 * mismo patrón que [pe.edu.upeu.acopioleche.data.sqldelight.DatabaseDriverFactory] y
 * [pe.edu.upeu.acopioleche.data.sync.ConnectivityObserver]: interfaz simple, `ServiceLocator.init`
 * recibe la implementación ya construida desde cada plataforma.
 *
 * No es `suspend`: ambas implementaciones son operaciones locales de baja latencia (preferencias
 * cifradas / archivo pequeño), igual que la API síncrona de `SharedPreferences` en la que se
 * apoya la implementación Android.
 */
interface TokenStorage {
    fun guardar(usuarioId: String, token: String)

    fun leer(): SesionToken?

    fun limpiar()
}
