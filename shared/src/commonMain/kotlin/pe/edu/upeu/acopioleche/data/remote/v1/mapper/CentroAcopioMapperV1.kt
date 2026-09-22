package pe.edu.upeu.acopioleche.data.remote.v1.mapper

import pe.edu.upeu.acopioleche.data.remote.v1.dto.CentroAcopioRemotoDto
import pe.edu.upeu.acopioleche.domain.model.CentroAcopio
import pe.edu.upeu.acopioleche.domain.model.TipoCentroAcopio

fun CentroAcopioRemotoDto.aDomain(): CentroAcopio =
    CentroAcopio(
        id = id,
        nombre = nombre,
        ubicacion = ubicacion,
        capacidadLitrosDia = capacidadLitrosDia.toDouble(),
        activo = activo,
        capacidadTanqueLitros = capacidadTanqueLitros.toDouble(),
        tipoCentro = TipoCentroAcopio.valueOf(tipoCentro),
        latitud = latitud.toDouble(),
        longitud = longitud.toDouble(),
    )
