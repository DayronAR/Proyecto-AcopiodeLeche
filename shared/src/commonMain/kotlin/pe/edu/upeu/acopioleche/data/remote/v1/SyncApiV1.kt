package pe.edu.upeu.acopioleche.data.remote.v1

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlin.time.Instant
import pe.edu.upeu.acopioleche.data.remote.v1.dto.BajadaResponseDto

/** Cliente REST de `/api/v1/sync/bajada` (`docs/api-contrato.md`, Fase 3). */
class SyncApiV1(
    private val client: HttpClient,
    private val baseUrl: () -> String = { NetworkConfigV1.baseUrl },
) {
    suspend fun bajada(desde: Instant?): ResultadoRed<BajadaResponseDto> =
        peticionRed {
            client.get("${baseUrl()}/sync/bajada") {
                desde?.let { parameter("desde", FechaHoraServidor.formatearConOffset(it)) }
            }
        }
}
