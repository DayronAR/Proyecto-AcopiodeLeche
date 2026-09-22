package pe.edu.upeu.acopioleche.domain.repository

import kotlinx.coroutines.flow.Flow
import pe.edu.upeu.acopioleche.domain.model.RangoCalidad

/**
 * Catálogo global de rangos fisicoquímicos (RF-04/RF-05), poblado por la bajada
 * (`/api/v1/sync/bajada`, `docs/api-contrato.md`) — ya no una constante fija en el cliente. No
 * hay baja lógica para esta entidad (el contrato no la define, ver "Baja lógica por entidad").
 */
interface RangoCalidadRepository {
    fun observarRangos(): Flow<List<RangoCalidad>>

    suspend fun upsertar(rango: RangoCalidad)
}
