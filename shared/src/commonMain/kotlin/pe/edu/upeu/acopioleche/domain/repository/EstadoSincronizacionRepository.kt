package pe.edu.upeu.acopioleche.domain.repository

import kotlin.time.Instant

/**
 * Cursor de la bajada incremental (`servidor_hasta`, `docs/api-contrato.md`): el instante que se
 * manda como `desde` en la siguiente sincronización. `null` antes de la primera bajada exitosa
 * (el cliente manda la petición sin `desde` en ese caso, y el servidor devuelve todo lo vigente).
 */
interface EstadoSincronizacionRepository {
    suspend fun obtenerServidorHasta(): Instant?

    suspend fun guardarServidorHasta(instante: Instant)
}
