package pe.edu.upeu.acopioleche.data.remote

/**
 * Configuración del backend Laravel. `baseUrl` la fija cada plataforma al arrancar, vía
 * `ServiceLocator.init(baseUrlBackend = ...)` — Android la arma con `BuildConfig.DEV_SERVER_HOST`
 * (debug, desde `local.properties`, propio de cada equipo) o `BuildConfig.RELEASE_API_BASE_URL`
 * (release, HTTPS); Desktop usa `localhost` fijo. Este objeto ya no hardcodea ningún host — el
 * valor de acá abajo es solo el respaldo antes de que `init()` corra (no debería usarse nunca en
 * la práctica, ninguna pantalla toca la red antes de eso).
 */
object NetworkConfig {
    var baseUrl: String = "http://10.0.2.2:8000/api"
}

/**
 * Único punto de inyección del token de autenticación contra el backend. Todavía no hay login
 * remoto (el login sigue siendo 100% local con SQLite), así que `token` queda en `null` por
 * ahora. Cuando se agregue autenticación contra Laravel, basta con asignar el token acá —
 * `HttpClientFactory` ya lo agrega a cada request— sin tocar ninguna otra clase de esta capa.
 */
object AuthTokenProvider {
    @Volatile
    var token: String? = null
}
