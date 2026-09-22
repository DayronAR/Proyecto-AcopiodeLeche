package pe.edu.upeu.acopioleche.data.sql

import kotlin.time.Instant
import pe.edu.upeu.acopioleche.data.sqldelight.AcopioLecheDatabase
import pe.edu.upeu.acopioleche.domain.repository.EstadoSincronizacionRepository

class SqlEstadoSincronizacionRepository(
    database: AcopioLecheDatabase,
) : EstadoSincronizacionRepository {

    private val queries = database.estadoSincronizacionQueries

    override suspend fun obtenerServidorHasta(): Instant? =
        queries.selectServidorHasta().executeAsOneOrNull()?.servidorHasta?.let { Instant.parse(it) }

    override suspend fun guardarServidorHasta(instante: Instant) {
        queries.guardarServidorHasta(instante.toString())
    }
}
