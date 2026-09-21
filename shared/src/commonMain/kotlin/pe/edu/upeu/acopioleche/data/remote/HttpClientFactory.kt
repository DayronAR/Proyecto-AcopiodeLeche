package pe.edu.upeu.acopioleche.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Timeouts de red, con nombre propio para no perderlos entre los defaults de Ktor/CIO. Sin
 * [HttpTimeout] instalado, una petición contra un servidor que no responde (backend caído a
 * medias, firewall que descarta paquetes en silencio) puede colgar la sincronización
 * indefinidamente en vez de fallar y dejar el registro "pendiente" para el próximo intento.
 */
private object RedTimeouts {
    /**
     * Cuánto esperar a que se establezca la conexión TCP. 5s alcanza de sobra para loopback/LAN
     * (emulador, celular en la misma red, Desktop-localhost) y falla rápido si el servidor de
     * desarrollo simplemente no está levantado, en vez de dejar la UI de "Sincronizar ahora"
     * colgada esperando un timeout de sistema operativo mucho más largo.
     */
    const val CONEXION_MS = 5_000L

    /**
     * Cuánto esperar la respuesta completa una vez conectado. Más holgado que la conexión porque
     * cubre casos reales lentos pero no colgados: `php artisan serve` compilando en la primera
     * petición, o una red móvil con latencia alta si algún día el backend no es local.
     */
    const val PETICION_MS = 15_000L
}

/**
 * Construye el único `HttpClient` de la app. Todas las llamadas al backend Laravel pasan por
 * acá (vía las clases `*Api` de `data/remote/api`), así que este es el lugar para agregar
 * headers comunes, timeouts o reintentos más adelante sin tocar cada `*Api` una por una.
 */
object HttpClientFactory {
    fun create(): HttpClient =
        HttpClient(CIO) {
            expectSuccess = false

            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        encodeDefaults = true
                        isLenient = true
                    },
                )
            }

            install(Logging) {
                level = LogLevel.INFO
            }

            install(HttpTimeout) {
                connectTimeoutMillis = RedTimeouts.CONEXION_MS
                requestTimeoutMillis = RedTimeouts.PETICION_MS
            }

            // Único punto de inyección de autenticación (ver AuthTokenProvider): el bloque de
            // defaultRequest se evalúa en cada request, así que basta con asignar
            // `AuthTokenProvider.token` desde donde sea para que empiece a viajar en el header.
            defaultRequest {
                AuthTokenProvider.token?.let { token -> header(HttpHeaders.Authorization, "Bearer $token") }
            }
        }
}
