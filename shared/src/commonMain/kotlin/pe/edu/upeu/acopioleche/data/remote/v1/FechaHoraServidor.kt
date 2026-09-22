package pe.edu.upeu.acopioleche.data.remote.v1

import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * `docs/api-contrato.md` exige ISO-8601 CON offset, siempre `America/Lima` (`-05:00`, Perú no
 * observa horario de verano) — nunca el `Z` (UTC) que produce `Instant.toString()` por defecto.
 * Perú no tiene DST, así que el offset es un literal fijo, no un cálculo de zona horaria.
 */
object FechaHoraServidor {
    private const val OFFSET_LIMA = "-05:00"
    private val ZONA_LIMA = TimeZone.of("America/Lima")

    /**
     * Para mandar `desde` en la petición de bajada. No usa `LocalDateTime.toString()` a secas:
     * omite los segundos cuando son 0 (ej. "14:30" en vez de "14:30:00"), y el contrato exige el
     * formato completo `Y-m-d\TH:i:sP`.
     */
    fun formatearConOffset(instante: Instant): String {
        val dt = instante.toLocalDateTime(ZONA_LIMA)
        val hora = dt.hour.toString().padStart(2, '0')
        val minuto = dt.minute.toString().padStart(2, '0')
        val segundo = dt.second.toString().padStart(2, '0')
        return "${dt.date}T$hora:$minuto:$segundo$OFFSET_LIMA"
    }

    /** `Instant.parse` de kotlin.time ya entiende ISO-8601 con offset explícito (ej. "-05:00"). */
    fun parsear(iso: String): Instant = Instant.parse(iso)
}
