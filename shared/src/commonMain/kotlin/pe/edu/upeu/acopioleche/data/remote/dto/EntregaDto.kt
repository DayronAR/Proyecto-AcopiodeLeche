package pe.edu.upeu.acopioleche.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Espejo JSON de [pe.edu.upeu.acopioleche.domain.model.Entrega] para el backend Laravel — solo
 * push (app → servidor), sin `actualizado_en` ni `eliminado`: a diferencia de Proveedor, Entrega
 * no sincroniza en sentido servidor → app (ver docs/sincronizacion.md, "Próximos pasos"). El
 * discriminador `estado_tipo` y las columnas específicas por variante espejan 1:1 la tabla
 * `entregas` del backend (misma forma aplanada que ya usa `EntregaEntity` en SQLDelight).
 */
@Serializable
data class EntregaDto(
    val id: String,
    @SerialName("proveedor_id") val proveedorId: String,
    @SerialName("acopiador_id") val acopiadorId: String? = null,
    @SerialName("centro_acopio_id") val centroAcopioId: String,
    val fecha: String,
    val turno: String,
    @SerialName("volumen_litros") val volumenLitros: Double,
    @SerialName("cantidad_porongos") val cantidadPorongos: Int,
    @SerialName("volumen_planta_litros") val volumenPlantaLitros: Double? = null,
    @SerialName("estado_tipo") val estadoTipo: String,
    @SerialName("estado_motivo_rechazo") val estadoMotivoRechazo: String? = null,
    @SerialName("estado_motivo_no_recogida") val estadoMotivoNoRecogida: String? = null,
    @SerialName("estado_transportista_id") val estadoTransportistaId: String? = null,
    @SerialName("estado_hora_salida") val estadoHoraSalida: String? = null,
    @SerialName("estado_liquidacion_id") val estadoLiquidacionId: String? = null,
    @SerialName("estado_cancelacion_motivo") val estadoCancelacionMotivo: String? = null,
    @SerialName("estado_cancelacion_por") val estadoCancelacionPor: String? = null,
    @SerialName("estado_cancelacion_fecha_hora") val estadoCancelacionFechaHora: String? = null,
)
