package pe.edu.upeu.acopioleche.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pe.edu.upeu.acopioleche.data.sqldelight.AcopioLecheDatabase
import pe.edu.upeu.acopioleche.data.sqldelight.RangoCalidadEntity
import pe.edu.upeu.acopioleche.domain.model.ParametroCalidad
import pe.edu.upeu.acopioleche.domain.model.RangoCalidad
import pe.edu.upeu.acopioleche.domain.repository.RangoCalidadRepository

/**
 * Sin `seed()` a propósito, a diferencia de [SqlCentroAcopioRepository]/[SqlPrecioTemporadaRepository]:
 * este catálogo es exclusivamente del servidor (bajada, `docs/api-contrato.md`), no un dato de
 * ejemplo local — queda vacío hasta la primera sincronización exitosa.
 */
class SqlRangoCalidadRepository(
    database: AcopioLecheDatabase,
) : RangoCalidadRepository {

    private val queries = database.rangoCalidadQueries

    override fun observarRangos(): Flow<List<RangoCalidad>> =
        queries.selectTodos().asFlow().mapToList(Dispatchers.Default).map { filas -> filas.map { it.toDomain() } }

    override suspend fun upsertar(rango: RangoCalidad) {
        queries.insertar(
            id = rango.id,
            parametro = rango.parametro.name,
            rangoMin = rango.rangoMin,
            rangoMax = rango.rangoMax,
        )
    }

    private fun RangoCalidadEntity.toDomain(): RangoCalidad =
        RangoCalidad(
            id = id,
            parametro = ParametroCalidad.valueOf(parametro),
            rangoMin = rangoMin,
            rangoMax = rangoMax,
        )
}
