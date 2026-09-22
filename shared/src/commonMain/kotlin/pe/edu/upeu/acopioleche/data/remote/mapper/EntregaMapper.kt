package pe.edu.upeu.acopioleche.data.remote.mapper

import pe.edu.upeu.acopioleche.data.remote.dto.EntregaDto
import pe.edu.upeu.acopioleche.domain.model.Entrega
import pe.edu.upeu.acopioleche.domain.model.EstadoEntrega

/**
 * Aplana [EstadoEntrega] (jerarquía cerrada) al discriminador `estado_tipo` + columnas por
 * variante, igual que `SqlEntregaRepository` para SQLite — pero mapeando desde el modelo de
 * dominio tipado, no desde una entidad SQL: cada campo sale de su variante exacta sin ambigüedad,
 * a diferencia de la columna `estadoMotivoTexto` que SQLite comparte entre `NoRecogida` y
 * `Cancelada` — acá cada una tiene su propio campo JSON (`estado_motivo_no_recogida` /
 * `estado_cancelacion_motivo`), como ya lo espera la tabla `entregas` del backend.
 */
fun Entrega.toDto(): EntregaDto {
    val columnas = estado.aColumnasRemotas()
    return EntregaDto(
        id = id,
        proveedorId = proveedorId,
        acopiadorId = acopiadorId,
        centroAcopioId = centroAcopioId,
        fecha = fecha.toString(),
        turno = turno.name,
        volumenLitros = volumenLitros,
        cantidadPorongos = cantidadPorongos,
        volumenPlantaLitros = volumenPlantaLitros,
        estadoTipo = columnas.tipo,
        estadoMotivoRechazo = columnas.motivoRechazo,
        estadoMotivoNoRecogida = columnas.motivoNoRecogida,
        estadoTransportistaId = columnas.transportistaId,
        estadoHoraSalida = columnas.horaSalida,
        estadoLiquidacionId = columnas.liquidacionId,
        estadoCancelacionMotivo = columnas.cancelacionMotivo,
        estadoCancelacionPor = columnas.cancelacionPor,
        estadoCancelacionFechaHora = columnas.cancelacionFechaHora,
    )
}

private data class ColumnasEstadoRemoto(
    val tipo: String,
    val motivoRechazo: String? = null,
    val motivoNoRecogida: String? = null,
    val transportistaId: String? = null,
    val horaSalida: String? = null,
    val liquidacionId: String? = null,
    val cancelacionMotivo: String? = null,
    val cancelacionPor: String? = null,
    val cancelacionFechaHora: String? = null,
)

private fun EstadoEntrega.aColumnasRemotas(): ColumnasEstadoRemoto =
    when (this) {
        is EstadoEntrega.Pendiente -> ColumnasEstadoRemoto(tipo = "PENDIENTE")
        is EstadoEntrega.Aceptada -> ColumnasEstadoRemoto(tipo = "ACEPTADA")
        is EstadoEntrega.Rechazada -> ColumnasEstadoRemoto(tipo = "RECHAZADA", motivoRechazo = motivo.name)
        is EstadoEntrega.NoRecogida -> ColumnasEstadoRemoto(tipo = "NO_RECOGIDA", motivoNoRecogida = motivo)
        is EstadoEntrega.EnTransitoAPlanta -> ColumnasEstadoRemoto(
            tipo = "EN_TRANSITO",
            transportistaId = transportistaId,
            horaSalida = horaSalida.toString(),
        )
        is EstadoEntrega.Liquidada -> ColumnasEstadoRemoto(tipo = "LIQUIDADA", liquidacionId = liquidacionId)
        is EstadoEntrega.Cancelada -> ColumnasEstadoRemoto(
            tipo = "CANCELADA",
            cancelacionMotivo = motivo,
            cancelacionPor = canceladaPor,
            cancelacionFechaHora = fechaHora.toString(),
        )
    }
