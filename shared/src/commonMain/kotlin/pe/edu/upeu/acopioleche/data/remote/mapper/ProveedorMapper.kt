package pe.edu.upeu.acopioleche.data.remote.mapper

import kotlinx.datetime.LocalDateTime
import pe.edu.upeu.acopioleche.data.remote.dto.ProveedorDto
import pe.edu.upeu.acopioleche.domain.model.CalificacionProveedor
import pe.edu.upeu.acopioleche.domain.model.Proveedor

fun ProveedorDto.toDomain(): Proveedor =
    Proveedor(
        id = id,
        nombre = nombre,
        documento = documento,
        telefono = telefono,
        sector = sector,
        entregaDirectaEnPlanta = entregaDirectaEnPlanta,
        numeroVacas = numeroVacas,
        calificacion = CalificacionProveedor.valueOf(calificacion),
        activo = activo,
    )

/**
 * `actualizadoEn` del backend es SIEMPRE UTC (Laravel corre con `config('app.timezone') = UTC`),
 * aunque el `LocalDateTime` resultante no lleve zona explícita en el tipo — quien compare este
 * valor (`SqlProveedorRepository.aplicarCambioRemoto`/`aplicarEliminacionRemota`) debe hacerlo
 * contra otro valor igualmente en UTC (ver `SqlProveedorRepository.ahora()`), nunca contra hora
 * local del dispositivo.
 */
fun ProveedorDto.actualizadoEnLocalDateTime(): LocalDateTime = LocalDateTime.parse(actualizadoEn)

fun Proveedor.toDto(actualizadoEn: LocalDateTime, eliminado: Boolean = false): ProveedorDto =
    ProveedorDto(
        id = id,
        nombre = nombre,
        documento = documento,
        telefono = telefono,
        sector = sector,
        entregaDirectaEnPlanta = entregaDirectaEnPlanta,
        numeroVacas = numeroVacas,
        calificacion = calificacion.name,
        activo = activo,
        actualizadoEn = actualizadoEn.toString(),
        eliminado = eliminado,
    )
