package pe.edu.upeu.acopioleche.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import pe.edu.upeu.acopioleche.data.remote.v1.ErrorRed
import pe.edu.upeu.acopioleche.data.remote.v1.FechaHoraServidor
import pe.edu.upeu.acopioleche.data.remote.v1.ResultadoRed
import pe.edu.upeu.acopioleche.data.remote.v1.SyncApiV1
import pe.edu.upeu.acopioleche.data.remote.v1.dto.BajadaResponseDto
import pe.edu.upeu.acopioleche.data.remote.v1.mapper.aDomain
import pe.edu.upeu.acopioleche.di.SesionManager
import pe.edu.upeu.acopioleche.domain.repository.CentroAcopioRepository
import pe.edu.upeu.acopioleche.domain.repository.EstadoSincronizacionRepository
import pe.edu.upeu.acopioleche.domain.repository.PrecioTemporadaRepository
import pe.edu.upeu.acopioleche.domain.repository.ProveedorRepository
import pe.edu.upeu.acopioleche.domain.repository.RangoCalidadRepository
import pe.edu.upeu.acopioleche.domain.repository.RutaRepository

/**
 * Bajada incremental (`GET /api/v1/sync/bajada`, `docs/api-contrato.md`, Fase 3). A diferencia de
 * [ProveedorSyncManager]/[EntregaSyncManager] (piloto de subida), esta sincronización es de solo
 * lectura: nunca sube nada, nunca toca [pe.edu.upeu.acopioleche.domain.repository.EntregaRepository]
 * — las entregas pendientes de envío quedan intactas porque este manager ni siquiera conoce ese
 * repositorio.
 *
 * `rutas`/`centros_acopio`/`precios_temporada`/`rangos_calidad` se aplican con reemplazo directo
 * por id ("reemplazo idempotente por id", contrato): no hay noción de conflicto con datos locales
 * pendientes de subir para esas entidades. `proveedores` sí puede chocar con una edición local sin
 * sincronizar del piloto `/api/proveedores` (mismo `ProveedorEntity`), así que reutiliza
 * [ProveedorRepository.aplicarCambioRemoto] — su regla "el más reciente gana" evita que una
 * bajada repetida pise una edición local recién hecha en el campo.
 *
 * Baja lógica (contrato, "Baja lógica por entidad"): `proveedores`/`centros_acopio` con
 * `activo = false` se guardan igual, nunca se borran — ninguna de las llamadas de este manager usa
 * `eliminar`/`aplicarEliminacionRemota`.
 */
class BajadaSyncManager(
    private val syncApi: SyncApiV1,
    private val rutaRepository: RutaRepository,
    private val proveedorRepository: ProveedorRepository,
    private val centroAcopioRepository: CentroAcopioRepository,
    private val precioTemporadaRepository: PrecioTemporadaRepository,
    private val rangoCalidadRepository: RangoCalidadRepository,
    private val estadoSincronizacionRepository: EstadoSincronizacionRepository,
    private val sesionManager: SesionManager,
) : SincronizadorDeEntidad {

    override val nombreEntidad: String = "Bajada"

    override suspend fun sincronizar(): ResultadoSincronizacion {
        try {
            val desde = estadoSincronizacionRepository.obtenerServidorHasta()
            return when (val resultado = syncApi.bajada(desde)) {
                is ResultadoRed.Exito -> {
                    aplicar(resultado.datos)
                    ResultadoSincronizacion(
                        entidad = nombreEntidad,
                        recibidos = resultado.datos.rutas.size + resultado.datos.proveedores.size +
                            resultado.datos.centrosAcopio.size + resultado.datos.preciosTemporada.size +
                            resultado.datos.rangosCalidad.size,
                    )
                }
                is ResultadoRed.Fallo -> {
                    if (resultado.error is ErrorRed.NoAutenticado) {
                        sesionManager.cerrarPorTokenInvalido()
                    }
                    ResultadoSincronizacion(entidad = nombreEntidad, error = descripcion(resultado.error))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return ResultadoSincronizacion(entidad = nombreEntidad, error = e.message ?: "Error desconocido")
        }
    }

    private suspend fun aplicar(datos: BajadaResponseDto) {
        datos.rutas.forEach { rutaRepository.asignarRuta(it.aDomain()) }
        datos.proveedores.forEach { dto ->
            val actualizadoEnUtc = FechaHoraServidor.parsear(dto.actualizadoEn).toLocalDateTime(TimeZone.UTC)
            proveedorRepository.aplicarCambioRemoto(dto.aDomain(), actualizadoEnUtc)
        }
        datos.centrosAcopio.forEach { centroAcopioRepository.guardar(it.aDomain()) }
        datos.preciosTemporada.forEach { precioTemporadaRepository.guardar(it.aDomain()) }
        datos.rangosCalidad.forEach { rangoCalidadRepository.upsertar(it.aDomain()) }
        estadoSincronizacionRepository.guardarServidorHasta(FechaHoraServidor.parsear(datos.servidorHasta))
    }

    private fun descripcion(error: ErrorRed): String =
        when (error) {
            ErrorRed.SinConexion -> "Sin conexión"
            ErrorRed.NoAutenticado -> "Sesión expirada"
            is ErrorRed.SinPermiso -> error.mensaje
            is ErrorRed.DatosInvalidos -> error.mensaje
            is ErrorRed.CuentaBloqueada -> error.mensaje
            is ErrorRed.ErrorServidor -> error.mensaje
        }
}
