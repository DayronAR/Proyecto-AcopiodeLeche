package pe.edu.upeu.acopioleche.data.remote.v1.mapper

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import pe.edu.upeu.acopioleche.data.remote.v1.FechaHoraServidor
import pe.edu.upeu.acopioleche.data.remote.v1.dto.ParadaRutaDto
import pe.edu.upeu.acopioleche.data.remote.v1.dto.RutaRemotaDto
import pe.edu.upeu.acopioleche.data.remote.v1.dto.UbicacionParadaDto
import pe.edu.upeu.acopioleche.domain.model.EstadoParada
import pe.edu.upeu.acopioleche.domain.model.EstadoRuta
import pe.edu.upeu.acopioleche.domain.model.ParadaRuta
import pe.edu.upeu.acopioleche.domain.model.RutaAcopio
import pe.edu.upeu.acopioleche.domain.model.UbicacionParada

fun UbicacionParadaDto.aDomain(): UbicacionParada =
    UbicacionParada(
        id = id,
        nombre = nombre,
        latitud = latitud.toDouble(),
        longitud = longitud.toDouble(),
        referencia = referencia,
    )

fun ParadaRutaDto.aDomain(): ParadaRuta =
    ParadaRuta(
        orden = orden,
        proveedorId = proveedorId,
        estadoParada = EstadoParada.valueOf(estadoParada),
        ubicacion = ubicacion?.aDomain(),
    )

/**
 * `fechaHoraCierre` viaja con offset (`-05:00`, ver `docs/api-contrato.md`); se convierte a la
 * hora local (Lima) porque el dominio [RutaAcopio.fechaHoraCierre] es `LocalDateTime` sin zona,
 * mismo criterio que [pe.edu.upeu.acopioleche.data.sql.SqlRutaRepository.cerrarRuta].
 */
fun RutaRemotaDto.aDomain(): RutaAcopio =
    RutaAcopio(
        id = id,
        nombre = nombre,
        acopiadorId = acopiadorId,
        centroSectorId = centroSectorId,
        fecha = LocalDate.parse(fecha),
        paradas = paradas.map { it.aDomain() },
        estado = EstadoRuta.valueOf(estado),
        volumenDescargadoLitros = volumenDescargadoLitros?.toDouble(),
        fechaHoraCierre = fechaHoraCierre?.let { FechaHoraServidor.parsear(it).toLocalDateTime(TimeZone.currentSystemDefault()) },
    )
