package pe.edu.upeu.acopioleche

import pe.edu.upeu.acopioleche.presentation.core.AppLogger

/**
 * Resuelve la URL base del backend para Android. Debug: si `local.properties` trae
 * `dev.api.url` (URL completa, con esquema y ruta — típicamente un túnel tipo Cloudflare/ngrok
 * para probar desde un celular fuera de la LAN), se usa tal cual, sin recomponerla; si no,
 * mantiene el comportamiento de siempre, `http://<DEV_SERVER_HOST>:8000/api` con el host propio
 * de cada equipo (ver `local.properties.example` y `androidApp/build.gradle.kts`). Release:
 * exige una URL HTTPS fijada en build time (`RELEASE_API_BASE_URL`) — si falta o no es HTTPS, NO
 * cae al host de desarrollo (ni siquiera existiría fuera de la red de quien compiló el build): la
 * app arranca igual (es offline-first, la sincronización es una mejora, no un requisito) pero
 * cualquier intento de red falla rápido y de forma reconocible.
 */
internal fun resolverBaseUrlBackend(): String =
    if (BuildConfig.DEBUG) {
        BuildConfig.DEV_API_URL.ifBlank { "http://${BuildConfig.DEV_SERVER_HOST}:8000/api" }
    } else {
        val url = BuildConfig.RELEASE_API_BASE_URL
        if (url.isBlank() || !url.startsWith("https://")) {
            AppLogger.warn(
                tag = "NetworkConfig",
                mensaje = "RELEASE_API_BASE_URL no configurada o no es HTTPS (\"$url\"): la sincronización " +
                    "con el backend queda inhabilitada en este build. La app sigue funcionando 100% offline.",
            )
            URL_BACKEND_NO_CONFIGURADO
        } else {
            url
        }
    }

/**
 * Base de `/api/v1` (login + bajada, `docs/api-contrato.md`): el mismo backend Laravel que
 * [resolverBaseUrlBackend] expone además esta superficie versionada — nunca un host ni una URL de
 * producción distintos escritos a mano acá, para no desincronizar ambos si `RELEASE_API_BASE_URL`
 * cambia. En debug con el host por defecto, esto resuelve a `http://10.0.2.2:8000/api/v1`.
 */
internal fun resolverBaseUrlV1Backend(): String = "${resolverBaseUrlBackend()}/v1"

/**
 * URL deliberadamente inválida (dominio reservado RFC 2606, nunca resuelve) para que un intento
 * de sincronización sin `RELEASE_API_BASE_URL` configurada falle de inmediato y de forma
 * reconocible en logs, en vez de apuntar en silencio a un host de desarrollo inalcanzable.
 */
private const val URL_BACKEND_NO_CONFIGURADO = "https://backend-no-configurado.invalid/api"
