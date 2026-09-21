package pe.edu.upeu.acopioleche.domain.repository

import kotlinx.coroutines.flow.Flow
import pe.edu.upeu.acopioleche.domain.model.Entrega

interface EntregaRepository {
    fun observarEntregasDeHoy(): Flow<List<Entrega>>

    /** Historial completo de un proveedor (RF-08), no solo hoy — habilitado por la persistencia de la Fase 2. */
    fun observarEntregasDe(proveedorId: String): Flow<List<Entrega>>

    /** Todas las entregas de todos los proveedores (RF-27: liquidaciones semanales por proveedor). */
    fun observarTodasLasEntregas(): Flow<List<Entrega>>

    fun observarPendientesDeSincronizar(): Flow<List<Entrega>>

    /**
     * Volumen total (litros) por día del ciclo de acopio EN CURSO, jueves→miércoles (ver
     * [pe.edu.upeu.acopioleche.domain.service.CicloSemanal]) — índice 0 = jueves de inicio del
     * ciclo, índice 6 = miércoles de cierre —, con 0.0 en los días sin entregas registradas
     * (incluidos los días futuros del ciclo en curso, que todavía no tienen entregas).
     */
    fun observarVolumenUltimaSemana(): Flow<List<Double>>

    suspend fun registrar(entrega: Entrega)

    suspend fun buscarPorId(id: String): Entrega?

    suspend fun eliminar(id: String)

    /**
     * Simulador local pre-existente (marca todo como enviado sin llamar a ningún backend) —
     * reemplazado por `EntregaSyncManager` vía `SyncCoordinator` (ver `data/sync/`). Se conserva
     * solo hasta que `ColaEnvioViewModel` deje de necesitarlo (ver PENDIENTES.md).
     */
    suspend fun sincronizarPendientes(): Int

    // --- Sincronización real con el backend Laravel (solo push, sin pull — ver
    // EntregaSyncManager y docs/sincronizacion.md) ---

    /**
     * El servidor confirmó la entrega con 2xx: limpia la marca de pendiente y, si la entrega
     * seguía [pe.edu.upeu.acopioleche.domain.model.EstadoEntrega.Pendiente], la acepta — mismo
     * criterio que ya aplicaba el simulador local (`aceptarPendientes`), ahora disparado por
     * confirmación real del servidor en vez de una llamada local simulada. Ver PENDIENTES.md
     * sobre si "aceptada" debería depender en cambio del análisis de calidad.
     */
    suspend fun marcarSincronizada(id: String)

    /**
     * El servidor rechazó la entrega con un error de cliente (4xx: validación, conflicto, FK).
     * Queda marcada con [motivo] y se excluye de [observarPendientesDeSincronizar] hasta que se
     * edite (ver [registrar]) o se llame a [reintentarSincronizacion] — reintentarla tal cual sin
     * que nada cambie repetiría el mismo error para siempre.
     */
    suspend fun marcarErrorSincronizacion(id: String, motivo: String)

    /** Limpia el error de sincronización sin editar la entrega, para que el próximo ciclo la reintente. */
    suspend fun reintentarSincronizacion(id: String)
}
