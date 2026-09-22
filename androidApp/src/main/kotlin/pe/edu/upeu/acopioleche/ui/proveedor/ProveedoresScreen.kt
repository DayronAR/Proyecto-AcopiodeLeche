package pe.edu.upeu.acopioleche.ui.proveedor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pe.edu.upeu.acopioleche.di.ServiceLocator
import pe.edu.upeu.acopioleche.domain.model.CalificacionProveedor
import pe.edu.upeu.acopioleche.domain.model.Proveedor
import pe.edu.upeu.acopioleche.domain.model.Sector
import pe.edu.upeu.acopioleche.domain.service.GeneradorId
import pe.edu.upeu.acopioleche.domain.service.redondearCoordenada
import pe.edu.upeu.acopioleche.presentation.core.UiState
import pe.edu.upeu.acopioleche.presentation.proveedor.ProveedorConEntregas
import pe.edu.upeu.acopioleche.presentation.proveedor.ProveedoresUiState
import pe.edu.upeu.acopioleche.presentation.proveedor.ProveedoresViewModel
import pe.edu.upeu.acopioleche.ui.components.AppTopBar
import pe.edu.upeu.acopioleche.ui.components.EstadoCargando
import pe.edu.upeu.acopioleche.ui.components.EstadoError
import pe.edu.upeu.acopioleche.ui.components.EstadoVacio
import pe.edu.upeu.acopioleche.ui.mapa.MapaOsmView
import pe.edu.upeu.acopioleche.ui.mapa.PuntoMapa
import pe.edu.upeu.acopioleche.ui.mapa.rememberSolicitarUbicacion
import pe.edu.upeu.acopioleche.ui.theme.FondoPantalla
import pe.edu.upeu.acopioleche.ui.theme.RojoAlerta
import pe.edu.upeu.acopioleche.ui.theme.TextoSecundario
import pe.edu.upeu.acopioleche.ui.theme.VerdeOscuro

@Composable
fun ProveedoresScreen() {
    val scope = rememberCoroutineScope()
    val viewModel = remember {
        ProveedoresViewModel(
            scope = scope,
            proveedorRepository = ServiceLocator.proveedorRepository,
            entregaRepository = ServiceLocator.entregaRepository,
        )
    }
    val uiState by viewModel.uiState.collectAsState()

    var proveedorAEditar by remember { mutableStateOf<ProveedorConEntregas?>(null) }
    var mostrarDialogoNuevo by remember { mutableStateOf(false) }
    var proveedorAEliminar by remember { mutableStateOf<ProveedorConEntregas?>(null) }
    var mensajeNotificacion by remember { mutableStateOf<String?>(null) }
    var mostrarMapa by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { AppTopBar(titulo = "Proveedores", subtitulo = "Padrón distrital") },
        containerColor = FondoPantalla,
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val cantidadTexto = (uiState as? UiState.Exito<ProveedoresUiState>)?.datos?.proveedores?.size?.let { "$it registrados" } ?: ""
                Text(text = cantidadTexto, style = MaterialTheme.typography.bodyMedium, color = TextoSecundario)
                Button(
                    onClick = { mostrarDialogoNuevo = true },
                    colors = ButtonDefaults.buttonColors(containerColor = VerdeOscuro, contentColor = Color.White),
                ) { Text("+ Nuevo proveedor") }
            }
            mensajeNotificacion?.let { msg ->
                Text(
                    text = msg,
                    color = VerdeOscuro,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !mostrarMapa, onClick = { mostrarMapa = false }, label = { Text("Lista") })
                FilterChip(selected = mostrarMapa, onClick = { mostrarMapa = true }, label = { Text("Mapa") })
            }
            Spacer(modifier = Modifier.height(10.dp))
            when (val estado = uiState) {
                UiState.Cargando -> EstadoCargando(modifier = Modifier.weight(1f))
                UiState.Vacio -> EstadoVacio(
                    mensaje = "No hay proveedores registrados. Usa '+ Nuevo proveedor' para agregar el primero.",
                    modifier = Modifier.weight(1f),
                )
                is UiState.Error -> EstadoError(mensaje = estado.mensaje, modifier = Modifier.weight(1f))
                is UiState.Exito -> if (mostrarMapa) {
                    MapaProveedores(proveedores = estado.datos.proveedores, modifier = Modifier.weight(1f))
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(estado.datos.proveedores) { proveedor ->
                            ProveedorRow(
                                proveedor = proveedor,
                                alEditar = { proveedorAEditar = proveedor },
                                alEliminar = { proveedorAEliminar = proveedor },
                            )
                        }
                    }
                }
            }
        }

        if (mostrarDialogoNuevo) {
            ProveedorFormDialog(
                proveedor = null,
                alDesestimar = { mostrarDialogoNuevo = false },
                alGuardar = { nuevo ->
                    viewModel.guardarProveedor(nuevo)
                    mostrarDialogoNuevo = false
                    mensajeNotificacion = "Proveedor '${nuevo.nombre}' registrado correctamente"
                },
            )
        }

        proveedorAEditar?.let { p ->
            ProveedorFormDialog(
                proveedor = p,
                alDesestimar = { proveedorAEditar = null },
                alGuardar = { editado ->
                    viewModel.guardarProveedor(editado)
                    proveedorAEditar = null
                    mensajeNotificacion = "Proveedor '${editado.nombre}' actualizado"
                },
            )
        }

        proveedorAEliminar?.let { p ->
            AlertDialog(
                onDismissRequest = { proveedorAEliminar = null },
                title = { Text("¿Eliminar proveedor?") },
                text = { Text("Si el proveedor '${p.nombre}' tiene entregas registradas, pasará a estado Inactivo/Retirado para preservar la trazabilidad. ¿Deseas continuar?") },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.eliminarProveedor(
                                id = p.id,
                                alDesactivarPorDependencias = {
                                    mensajeNotificacion = "El proveedor tenía entregas asociadas. Se marcó como Retirado/Inactivo."
                                },
                                alEliminarDefinitivo = {
                                    mensajeNotificacion = "Proveedor eliminado del padrón."
                                },
                            )
                            proveedorAEliminar = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RojoAlerta, contentColor = Color.White),
                    ) { Text("Eliminar / Desactivar") }
                },
                dismissButton = {
                    TextButton(onClick = { proveedorAEliminar = null }) { Text("Cancelar") }
                },
            )
        }
    }
}

/**
 * Mapa con todos los proveedores que tienen coordenadas guardadas; tocar un marcador muestra su
 * nombre. Si ninguno tiene coordenadas todavía, el mapa igual se muestra (vacío, sin marcadores)
 * centrado en la región de Puno con zoom regional — ver el centro por defecto de [MapaOsmView] —
 * en vez de un simple mensaje sin mapa.
 */
@Composable
private fun MapaProveedores(proveedores: List<ProveedorConEntregas>, modifier: Modifier = Modifier) {
    val conUbicacion = proveedores.filter { it.latitud != null && it.longitud != null }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (conUbicacion.isEmpty()) {
            Text(
                text = "Ningún proveedor tiene coordenadas guardadas todavía. Edítalos y usa el mapa o 'Usar mi ubicación' para agregarlas.",
                color = TextoSecundario,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        MapaOsmView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            puntos = conUbicacion.map { p -> PuntoMapa(id = p.id, etiqueta = p.nombre, latitud = p.latitud!!, longitud = p.longitud!!) },
            ajustarVistaATodosLosPuntos = true,
        )
    }
}

@Composable
private fun ProveedorFormDialog(
    proveedor: ProveedorConEntregas?,
    alDesestimar: () -> Unit,
    alGuardar: (Proveedor) -> Unit,
) {
    var nombre by remember { mutableStateOf(proveedor?.nombre ?: "") }
    var documento by remember { mutableStateOf(proveedor?.documento ?: "") }
    var telefono by remember { mutableStateOf(proveedor?.telefono ?: "") }
    var sector by remember { mutableStateOf(proveedor?.sector ?: Sector.NORTE) }
    var numeroVacasTexto by remember { mutableStateOf(proveedor?.numeroVacas?.toString() ?: "5") }
    var entregaDirectaEnPlanta by remember { mutableStateOf(proveedor?.entregaDirectaEnPlanta ?: false) }
    var activo by remember { mutableStateOf(proveedor?.activo ?: true) }
    var latitudTexto by remember { mutableStateOf(proveedor?.latitud?.toString() ?: "") }
    var longitudTexto by remember { mutableStateOf(proveedor?.longitud?.toString() ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var avisoUbicacion by remember { mutableStateOf<String?>(null) }

    val sectoresDisponibles = listOf(Sector.NORTE, Sector.SUR, Sector.ESTE, Sector.OESTE)

    val solicitarUbicacion = rememberSolicitarUbicacion(
        alObtenerUbicacion = { lat, lng ->
            latitudTexto = lat.toString()
            longitudTexto = lng.toString()
            avisoUbicacion = null
        },
        alFallar = { mensaje -> avisoUbicacion = mensaje },
    )

    AlertDialog(
        onDismissRequest = alDesestimar,
        title = { Text(if (proveedor == null) "Nuevo Proveedor" else "Editar Proveedor") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it; error = null },
                    label = { Text("Nombre completo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = documento,
                    onValueChange = { documento = it; error = null },
                    label = { Text("Documento (DNI/RUC)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = telefono,
                    onValueChange = { telefono = it; error = null },
                    label = { Text("Teléfono / Celular") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(text = "Sector", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sectoresDisponibles.forEach { s ->
                        FilterChip(
                            selected = sector == s,
                            onClick = { sector = s },
                            label = { Text(s) },
                        )
                    }
                }

                OutlinedTextField(
                    value = numeroVacasTexto,
                    onValueChange = { numeroVacasTexto = it },
                    label = { Text("Número de vacas") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Entrega directa en planta")
                    Switch(checked = entregaDirectaEnPlanta, onCheckedChange = { entregaDirectaEnPlanta = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Estado activo")
                    Switch(checked = activo, onCheckedChange = { activo = it })
                }

                Text(text = "Ubicación (opcional)", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(onClick = solicitarUbicacion, modifier = Modifier.fillMaxWidth()) {
                    Text("📍 Usar mi ubicación")
                }
                avisoUbicacion?.let { aviso ->
                    Text(text = aviso, color = TextoSecundario, style = MaterialTheme.typography.bodySmall)
                }

                val latitudActual = latitudTexto.toDoubleOrNull()
                val longitudActual = longitudTexto.toDoubleOrNull()
                MapaOsmView(
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    puntos = if (latitudActual != null && longitudActual != null) {
                        listOf(PuntoMapa(id = "seleccion", etiqueta = nombre.ifBlank { "Ubicación" }, latitud = latitudActual, longitud = longitudActual))
                    } else {
                        emptyList()
                    },
                    alTocarMapa = { lat, lng ->
                        latitudTexto = lat.toString()
                        longitudTexto = lng.toString()
                        avisoUbicacion = null
                    },
                )
                Text(
                    text = "Toca el mapa para marcar el punto, o escribe las coordenadas a mano.",
                    color = TextoSecundario,
                    style = MaterialTheme.typography.bodySmall,
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latitudTexto,
                        onValueChange = { latitudTexto = it },
                        label = { Text("Latitud") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = longitudTexto,
                        onValueChange = { longitudTexto = it },
                        label = { Text("Longitud") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }

                error?.let { err ->
                    Text(text = err, color = RojoAlerta, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (nombre.isBlank()) {
                        error = "Ingresa el nombre del proveedor"
                        return@Button
                    }

                    val latitudIngresada = latitudTexto.trim()
                    val longitudIngresada = longitudTexto.trim()
                    var latitudAGuardar: Double? = null
                    var longitudAGuardar: Double? = null
                    // Sin coordenadas (ambas vacías) es válido: el mapa nunca bloquea el guardado.
                    // Con alguna presente, deben ser números válidos y dentro de rango — sino se
                    // avisa y NO se guarda, para no persistir un punto sin sentido.
                    if (latitudIngresada.isNotEmpty() || longitudIngresada.isNotEmpty()) {
                        val lat = latitudIngresada.toDoubleOrNull()
                        val lng = longitudIngresada.toDoubleOrNull()
                        when {
                            lat == null || lng == null -> {
                                error = "Latitud y longitud deben ser números válidos, o dejarlas vacías"
                                return@Button
                            }
                            lat < -90.0 || lat > 90.0 -> {
                                error = "La latitud debe estar entre -90 y 90"
                                return@Button
                            }
                            lng < -180.0 || lng > 180.0 -> {
                                error = "La longitud debe estar entre -180 y 180"
                                return@Button
                            }
                            else -> {
                                latitudAGuardar = redondearCoordenada(lat)
                                longitudAGuardar = redondearCoordenada(lng)
                            }
                        }
                    }

                    val vacas = numeroVacasTexto.toIntOrNull() ?: 1
                    val idGenerado = proveedor?.id ?: GeneradorId.nuevo()
                    val objeto = Proveedor(
                        id = idGenerado,
                        nombre = nombre.trim(),
                        documento = documento.trim(),
                        telefono = telefono.trim(),
                        sector = sector,
                        entregaDirectaEnPlanta = entregaDirectaEnPlanta,
                        numeroVacas = vacas,
                        calificacion = proveedor?.calificacion ?: CalificacionProveedor.A,
                        activo = activo,
                        latitud = latitudAGuardar,
                        longitud = longitudAGuardar,
                    )
                    alGuardar(objeto)
                },
                colors = ButtonDefaults.buttonColors(containerColor = VerdeOscuro, contentColor = Color.White),
            ) { Text("Guardar") }
        },
        dismissButton = {
            OutlinedButton(onClick = alDesestimar) { Text("Cancelar") }
        },
    )
}
