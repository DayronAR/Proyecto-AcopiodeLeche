package pe.edu.upeu.acopioleche.data.remote.mapper

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import pe.edu.upeu.acopioleche.domain.model.Entrega
import pe.edu.upeu.acopioleche.domain.model.EstadoEntrega
import pe.edu.upeu.acopioleche.domain.model.MotivoRechazo
import pe.edu.upeu.acopioleche.domain.model.Turno

class EntregaMapperTest {

    private fun entrega(estado: EstadoEntrega) = Entrega(
        id = "ENT-1",
        proveedorId = "P-014",
        acopiadorId = "A-01",
        centroAcopioId = "CA-002",
        fecha = LocalDate(2026, 9, 10),
        turno = Turno.MANANA,
        volumenLitros = 120.0,
        estado = estado,
        cantidadPorongos = 4,
        volumenPlantaLitros = 118.0,
    )

    @Test
    fun `campos base se mapean tal cual, independientes del estado`() {
        val dto = entrega(EstadoEntrega.Pendiente).toDto()

        assertEquals("ENT-1", dto.id)
        assertEquals("P-014", dto.proveedorId)
        assertEquals("A-01", dto.acopiadorId)
        assertEquals("CA-002", dto.centroAcopioId)
        assertEquals("2026-09-10", dto.fecha)
        assertEquals("MANANA", dto.turno)
        assertEquals(120.0, dto.volumenLitros)
        assertEquals(4, dto.cantidadPorongos)
        assertEquals(118.0, dto.volumenPlantaLitros)
    }

    @Test
    fun `Pendiente mapea estado_tipo PENDIENTE sin ninguna columna especifica`() {
        val dto = entrega(EstadoEntrega.Pendiente).toDto()

        assertEquals("PENDIENTE", dto.estadoTipo)
        assertNull(dto.estadoMotivoRechazo)
        assertNull(dto.estadoMotivoNoRecogida)
        assertNull(dto.estadoTransportistaId)
        assertNull(dto.estadoHoraSalida)
        assertNull(dto.estadoLiquidacionId)
        assertNull(dto.estadoCancelacionMotivo)
        assertNull(dto.estadoCancelacionPor)
        assertNull(dto.estadoCancelacionFechaHora)
    }

    @Test
    fun `Aceptada mapea estado_tipo ACEPTADA sin ninguna columna especifica`() {
        val dto = entrega(EstadoEntrega.Aceptada).toDto()

        assertEquals("ACEPTADA", dto.estadoTipo)
        assertNull(dto.estadoMotivoRechazo)
        assertNull(dto.estadoMotivoNoRecogida)
        assertNull(dto.estadoCancelacionMotivo)
    }

    @Test
    fun `Rechazada mapea estado_motivo_rechazo, no toca estado_cancelacion_motivo ni estado_motivo_no_recogida`() {
        val dto = entrega(EstadoEntrega.Rechazada(motivo = MotivoRechazo.ADULTERACION_DETECTADA)).toDto()

        assertEquals("RECHAZADA", dto.estadoTipo)
        assertEquals("ADULTERACION_DETECTADA", dto.estadoMotivoRechazo)
        assertNull(dto.estadoMotivoNoRecogida)
        assertNull(dto.estadoCancelacionMotivo)
    }

    @Test
    fun `NoRecogida mapea a estado_motivo_no_recogida, NUNCA a estado_cancelacion_motivo`() {
        val dto = entrega(EstadoEntrega.NoRecogida(motivo = "Productor ausente")).toDto()

        assertEquals("NO_RECOGIDA", dto.estadoTipo)
        assertEquals("Productor ausente", dto.estadoMotivoNoRecogida)
        assertNull(dto.estadoCancelacionMotivo)
        assertNull(dto.estadoMotivoRechazo)
    }

    @Test
    fun `Cancelada mapea a estado_cancelacion_motivo, NUNCA a estado_motivo_no_recogida (separacion del campo compartido en SQLite)`() {
        val fechaHora = LocalDateTime(2026, 9, 10, 14, 30, 0)
        val dto = entrega(
            EstadoEntrega.Cancelada(motivo = "Error de registro", canceladaPor = "ADM-01", fechaHora = fechaHora),
        ).toDto()

        assertEquals("CANCELADA", dto.estadoTipo)
        assertEquals("Error de registro", dto.estadoCancelacionMotivo)
        assertEquals("ADM-01", dto.estadoCancelacionPor)
        assertEquals("2026-09-10T14:30", dto.estadoCancelacionFechaHora)
        // La ambigüedad que SÍ existe en EntregaEntity (SQLite): tanto NoRecogida como Cancelada
        // escriben en la misma columna `estadoMotivoTexto`. Acá deben quedar en campos JSON
        // completamente distintos, sin pisarse.
        assertNull(dto.estadoMotivoNoRecogida)
    }

    @Test
    fun `EnTransitoAPlanta mapea transportista y hora de salida, no toca campos de cancelacion`() {
        val horaSalida = LocalDateTime(2026, 9, 10, 9, 0, 0)
        val dto = entrega(
            EstadoEntrega.EnTransitoAPlanta(transportistaId = "T-01", horaSalida = horaSalida),
        ).toDto()

        assertEquals("EN_TRANSITO", dto.estadoTipo)
        assertEquals("T-01", dto.estadoTransportistaId)
        assertEquals("2026-09-10T09:00", dto.estadoHoraSalida)
        assertNull(dto.estadoCancelacionMotivo)
        assertNull(dto.estadoCancelacionPor)
    }

    @Test
    fun `Liquidada mapea estado_liquidacion_id`() {
        val dto = entrega(EstadoEntrega.Liquidada(liquidacionId = "LIQ-9")).toDto()

        assertEquals("LIQUIDADA", dto.estadoTipo)
        assertEquals("LIQ-9", dto.estadoLiquidacionId)
        assertNull(dto.estadoTransportistaId)
    }
}
