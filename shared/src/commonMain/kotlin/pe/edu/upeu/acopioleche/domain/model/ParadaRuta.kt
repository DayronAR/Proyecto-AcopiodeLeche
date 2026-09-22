package pe.edu.upeu.acopioleche.domain.model

data class ParadaRuta(
    val orden: Int,
    val proveedorId: String,
    val estadoParada: EstadoParada = EstadoParada.PENDIENTE,
    // EXTENSIÓN — solo viene del servidor (bajada), nunca se crea desde la UI local: null en
    // toda parada creada por AsignarRutaViewModel o en rutas de antes de la Fase 3 del backend.
    val ubicacion: UbicacionParada? = null,
)
