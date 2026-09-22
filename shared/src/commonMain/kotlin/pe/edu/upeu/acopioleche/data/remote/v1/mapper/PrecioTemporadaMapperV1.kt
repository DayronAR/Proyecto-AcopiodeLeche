package pe.edu.upeu.acopioleche.data.remote.v1.mapper

import kotlinx.datetime.LocalDate
import pe.edu.upeu.acopioleche.data.remote.v1.dto.PrecioTemporadaRemotoDto
import pe.edu.upeu.acopioleche.domain.model.PrecioTemporada

fun PrecioTemporadaRemotoDto.aDomain(): PrecioTemporada =
    PrecioTemporada(
        id = id,
        nombreTemporada = nombreTemporada,
        fechaInicio = LocalDate.parse(fechaInicio),
        fechaFin = LocalDate.parse(fechaFin),
        precioPorLitro = precioPorLitro.toDouble(),
    )
