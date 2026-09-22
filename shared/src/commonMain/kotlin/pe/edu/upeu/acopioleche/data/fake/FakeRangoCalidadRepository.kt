package pe.edu.upeu.acopioleche.data.fake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pe.edu.upeu.acopioleche.domain.model.RangoCalidad
import pe.edu.upeu.acopioleche.domain.repository.RangoCalidadRepository

/** Vacío por defecto: en la app real este catálogo solo lo llena la bajada del servidor. */
class FakeRangoCalidadRepository : RangoCalidadRepository {

    private val _rangos: MutableStateFlow<List<RangoCalidad>> = MutableStateFlow(emptyList())
    private val rangos: StateFlow<List<RangoCalidad>> = _rangos.asStateFlow()

    override fun observarRangos(): StateFlow<List<RangoCalidad>> = rangos

    override suspend fun upsertar(rango: RangoCalidad) {
        _rangos.value = _rangos.value.filterNot { it.id == rango.id } + rango
    }
}
