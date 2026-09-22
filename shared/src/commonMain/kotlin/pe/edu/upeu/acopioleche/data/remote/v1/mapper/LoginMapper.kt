package pe.edu.upeu.acopioleche.data.remote.v1.mapper

import pe.edu.upeu.acopioleche.data.remote.v1.dto.UsuarioRemotoDto
import pe.edu.upeu.acopioleche.domain.model.RolUsuario
import pe.edu.upeu.acopioleche.domain.model.SesionActiva

fun UsuarioRemotoDto.aSesionActiva(): SesionActiva =
    SesionActiva(
        usuarioId = id,
        nombreCompleto = nombreCompleto,
        rol = RolUsuario.valueOf(rol),
        centroAcopioId = centroAcopioId,
        proveedorId = proveedorId,
    )
