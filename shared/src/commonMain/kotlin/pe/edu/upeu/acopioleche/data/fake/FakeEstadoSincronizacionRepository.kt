package pe.edu.upeu.acopioleche.data.fake

import kotlin.time.Instant
import pe.edu.upeu.acopioleche.domain.repository.EstadoSincronizacionRepository

class FakeEstadoSincronizacionRepository : EstadoSincronizacionRepository {

    private var servidorHasta: Instant? = null

    override suspend fun obtenerServidorHasta(): Instant? = servidorHasta

    override suspend fun guardarServidorHasta(instante: Instant) {
        servidorHasta = instante
    }
}
