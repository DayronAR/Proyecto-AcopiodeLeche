package pe.edu.upeu.acopioleche.data.remote.v1.mapper

import pe.edu.upeu.acopioleche.data.remote.v1.dto.ProveedorRemotoDto
import pe.edu.upeu.acopioleche.domain.model.CalificacionProveedor
import pe.edu.upeu.acopioleche.domain.model.Proveedor

fun ProveedorRemotoDto.aDomain(): Proveedor =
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
