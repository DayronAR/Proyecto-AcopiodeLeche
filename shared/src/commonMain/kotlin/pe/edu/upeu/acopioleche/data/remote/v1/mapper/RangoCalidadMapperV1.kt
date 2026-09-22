package pe.edu.upeu.acopioleche.data.remote.v1.mapper

import pe.edu.upeu.acopioleche.data.remote.v1.dto.RangoCalidadRemotoDto
import pe.edu.upeu.acopioleche.domain.model.ParametroCalidad
import pe.edu.upeu.acopioleche.domain.model.RangoCalidad

fun RangoCalidadRemotoDto.aDomain(): RangoCalidad =
    RangoCalidad(
        id = id,
        parametro = ParametroCalidad.valueOf(parametro),
        rangoMin = rangoMin.toDouble(),
        rangoMax = rangoMax.toDouble(),
    )
