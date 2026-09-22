package pe.edu.upeu.acopioleche.data.remote.api

import io.ktor.client.HttpClient
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import pe.edu.upeu.acopioleche.data.remote.NetworkConfig
import pe.edu.upeu.acopioleche.data.remote.dto.EntregaDto

/**
 * Cliente REST para el recurso `entregas` del backend Laravel — solo push, un único verbo
 * (`PUT /entregas/{id}`, upsert por id: crea si no existe, actualiza si ya existe), a diferencia
 * de Proveedor que separa `POST`/`PUT`. `PUT` es idempotente por definición: reenviar la misma
 * entrega tras perder la respuesta (timeout, app cerrada a mitad de sync) no la duplica ni
 * cambia nada si el contenido es igual — ver `EntregaSyncManager`.
 */
class EntregaApi(
    private val client: HttpClient,
    private val baseUrl: () -> String = { NetworkConfig.baseUrl },
) {
    suspend fun guardar(dto: EntregaDto) {
        val respuesta = client.put("${baseUrl()}/entregas/${dto.id}") {
            contentType(ContentType.Application.Json)
            setBody(dto)
        }
        lanzarSiEsError(respuesta)
    }
}
