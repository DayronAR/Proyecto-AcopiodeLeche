package pe.edu.upeu.acopioleche.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import pe.edu.upeu.acopioleche.data.remote.api.EntregaApi
import pe.edu.upeu.acopioleche.data.remote.api.ValidacionRemotaException
import pe.edu.upeu.acopioleche.data.remote.mapper.toDto
import pe.edu.upeu.acopioleche.domain.repository.EntregaRepository

/**
 * Sincronizador de Entrega — solo push (app → servidor), sin pull: a diferencia de
 * [ProveedorSyncManager] no hay "el más reciente gana" contra un listado remoto (ver
 * docs/sincronizacion.md, "Próximos pasos").
 *
 * Política de errores por ítem, para no reintentar en bucle una entrega que el servidor ya
 * rechazó, pero sin confundir "el servidor no tiene esta ruta todavía" con "esta entrega está
 * mal":
 * - **Sin red, 5xx, 405 (verbo no soportado) o 404 sin body de validación** (ruta inexistente en
 *   el servidor desplegado — [ValidacionRemotaException.esErrorDeDatos] es `false`): corta el
 *   ciclo entero, igual que Proveedor — el resto de entregas, incluida la que falló, quedan
 *   pendientes para el próximo intento completo. Un despliegue de servidor desactualizado no debe
 *   marcar ninguna entrega como error permanente.
 * - **4xx de datos** (422 validación, 409 conflicto, error de FK — cualquier 4xx que no sea uno
 *   de los dos casos transitorios de arriba): NO corta el ciclo. Esa entrega puntual se marca con
 *   [pe.edu.upeu.acopioleche.domain.repository.EntregaRepository.marcarErrorSincronizacion]
 *   (visible en la cola de envío) y queda excluida de `observarPendientesDeSincronizar()` hasta
 *   que se edite o se pida reintentar explícitamente — reintentarla tal cual sin que nada cambie
 *   repetiría el mismo 4xx para siempre.
 *
 * Una entrega que seguía `Pendiente` y el servidor confirmó con 2xx se acepta ahí mismo (ver
 * `marcarSincronizada`) — mismo criterio que ya aplicaba el simulador local que reemplaza este
 * sincronizador, ahora disparado por confirmación real en vez de una llamada local simulada.
 */
class EntregaSyncManager(
    private val repository: EntregaRepository,
    private val api: EntregaApi,
) : SincronizadorDeEntidad {

    override val nombreEntidad: String = "Entrega"

    override suspend fun sincronizar(): ResultadoSincronizacion {
        var enviados = 0
        try {
            val pendientes = repository.observarPendientesDeSincronizar().first()
            pendientes.forEach { entrega ->
                try {
                    api.guardar(entrega.toDto())
                    repository.marcarSincronizada(entrega.id)
                    enviados++
                } catch (e: ValidacionRemotaException) {
                    if (e.esErrorDeDatos) {
                        repository.marcarErrorSincronizacion(entrega.id, e.message ?: "Error de validación")
                    } else {
                        throw e
                    }
                }
            }
            return ResultadoSincronizacion(entidad = nombreEntidad, enviados = enviados)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin conexión real, timeout, 5xx: lo ya enviado queda confirmado (marcarSincronizada
            // ya corrió), el resto sigue pendiente para el próximo intento. No se relanza: un
            // fallo de red no debe tumbar la app.
            return ResultadoSincronizacion(entidad = nombreEntidad, enviados = enviados, error = e.message ?: "Error de red desconocido")
        }
    }
}
