package pe.edu.upeu.acopioleche.data.remote.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import pe.edu.upeu.acopioleche.data.remote.NetworkConfig
import pe.edu.upeu.acopioleche.data.remote.dto.ProveedorDto

/**
 * Cliente REST para el recurso `proveedores` del backend Laravel. Ver el contrato de endpoints
 * en el resumen entregado junto con esta fase (método, ruta y forma del JSON). Es el único lugar
 * de la app que arma URLs/verbos HTTP para esta entidad; `ProveedorSyncManager` no conoce Ktor.
 *
 * `HttpClientFactory` configura `expectSuccess = false`, así que Ktor NUNCA lanza por su cuenta
 * ante un 4xx/5xx: cada método revisa el status code a mano antes de deserializar como
 * [ProveedorDto] (ver [lanzarSiEsError]). Sin esto, un 422 de validación intentaría
 * deserializarse igual como `ProveedorDto` y reventaría con un error de parseo genérico en vez
 * de propagar el mensaje real de validación.
 */
class ProveedorApi(
    private val client: HttpClient,
    private val baseUrl: () -> String = { NetworkConfig.baseUrl },
) {
    suspend fun listar(): List<ProveedorDto> {
        val respuesta = client.get("${baseUrl()}/proveedores")
        lanzarSiEsError(respuesta)
        return respuesta.body()
    }

    suspend fun crear(dto: ProveedorDto): ProveedorDto {
        val respuesta = client.post("${baseUrl()}/proveedores") {
            contentType(ContentType.Application.Json)
            setBody(dto)
        }
        lanzarSiEsError(respuesta)
        return respuesta.body()
    }

    suspend fun actualizar(id: String, dto: ProveedorDto): ProveedorDto {
        val respuesta = client.put("${baseUrl()}/proveedores/$id") {
            contentType(ContentType.Application.Json)
            setBody(dto)
        }
        lanzarSiEsError(respuesta)
        return respuesta.body()
    }

    suspend fun eliminar(id: String) {
        lanzarSiEsError(client.delete("${baseUrl()}/proveedores/$id"))
    }
}
