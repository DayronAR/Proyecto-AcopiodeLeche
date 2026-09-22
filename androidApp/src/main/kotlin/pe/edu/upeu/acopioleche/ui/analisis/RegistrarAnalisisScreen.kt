package pe.edu.upeu.acopioleche.ui.analisis

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import pe.edu.upeu.acopioleche.di.ServiceLocator
import pe.edu.upeu.acopioleche.di.SesionActivaHolder
import pe.edu.upeu.acopioleche.domain.model.CriterioAnalisis
import pe.edu.upeu.acopioleche.domain.model.OrigenDatoAnalisis
import pe.edu.upeu.acopioleche.domain.model.ResultadoAnalisis
import pe.edu.upeu.acopioleche.domain.model.ResultadoSancion
import pe.edu.upeu.acopioleche.domain.service.LecturaLactoescanOcrParser
import pe.edu.upeu.acopioleche.ocr.crearUriParaFotoTicket
import pe.edu.upeu.acopioleche.ocr.reconocerTextoDeTicket
import pe.edu.upeu.acopioleche.presentation.analisis.RegistrarAnalisisViewModel
import pe.edu.upeu.acopioleche.ui.components.AppCard
import pe.edu.upeu.acopioleche.ui.components.AppTopBar
import pe.edu.upeu.acopioleche.ui.components.SectionLabel
import pe.edu.upeu.acopioleche.ui.theme.AmbarPendiente
import pe.edu.upeu.acopioleche.ui.theme.FondoPantalla
import pe.edu.upeu.acopioleche.ui.theme.RojoAlerta
import pe.edu.upeu.acopioleche.ui.theme.TextoSecundario
import pe.edu.upeu.acopioleche.ui.theme.VerdeOscuro

@Composable
fun RegistrarAnalisisScreen(
    entregaId: String,
    alVolver: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val sesion by SesionActivaHolder.sesion.collectAsState()
    val sesionActiva = requireNotNull(sesion) { "RegistrarAnalisisScreen requiere una sesión activa" }
    val viewModel = remember(entregaId) {
        RegistrarAnalisisViewModel(
            scope = scope,
            entregaRepository = ServiceLocator.entregaRepository,
            proveedorRepository = ServiceLocator.proveedorRepository,
            analisisCalidadRepository = ServiceLocator.analisisCalidadRepository,
            sancionRepository = ServiceLocator.sancionRepository,
            capacitacionCorrectivaRepository = ServiceLocator.capacitacionCorrectivaRepository,
            notificacionRepository = ServiceLocator.notificacionRepository,
            reglasNegocio = ServiceLocator.reglasNegocio,
            entregaId = entregaId,
            tecnicoId = sesionActiva.usuarioId,
        )
    }
    val uiState by viewModel.uiState.collectAsState()
    val resultado = uiState.resultadoGuardado
    val rangosCalidad = ServiceLocator.reglasNegocio.rangosCalidad

    var procesandoOcr by remember { mutableStateOf(false) }
    var fotoUriPendiente by remember { mutableStateOf<Uri?>(null) }

    fun procesarFoto(uri: Uri) {
        scope.launch {
            procesandoOcr = true
            try {
                val texto = reconocerTextoDeTicket(context, uri)
                val lectura = LecturaLactoescanOcrParser.parsear(texto)
                viewModel.aplicarLecturaOcr(lectura)
            } catch (e: Exception) {
                viewModel.onOcrError("No se pudo leer el ticket (${e.message ?: "error desconocido"}). Completa los valores a mano.")
            } finally {
                procesandoOcr = false
            }
        }
    }

    val lanzadorCamara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { exito ->
        val uri = fotoUriPendiente
        if (exito && uri != null) {
            procesarFoto(uri)
        }
    }
    val lanzadorPermisoCamara = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) {
            val uri = crearUriParaFotoTicket(context)
            fotoUriPendiente = uri
            lanzadorCamara.launch(uri)
        } else {
            viewModel.onOcrError("Se necesita permiso de cámara para escanear el ticket. También podés ingresar los valores a mano.")
        }
    }

    fun alPulsarEscanear() {
        val tienePermiso = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (tienePermiso) {
            val uri = crearUriParaFotoTicket(context)
            fotoUriPendiente = uri
            lanzadorCamara.launch(uri)
        } else {
            lanzadorPermisoCamara.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        topBar = { AppTopBar(titulo = "Análisis en campo (LactoScan)", subtitulo = uiState.nombreProveedor, alVolver = alVolver) },
        containerColor = FondoPantalla,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (resultado != null) {
                ResultadoAnalisisContent(
                    resultado = resultado,
                    sancion = uiState.sancionAplicada,
                    advertenciaEstado = uiState.advertenciaEstado,
                    alVolver = alVolver,
                )
            } else {
                AppCard {
                    SectionLabel(texto = "Criterio de selección para análisis (RN-24)")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CriterioAnalisis.entries.forEach { criterio ->
                            val etiqueta = when (criterio) {
                                CriterioAnalisis.PROGRAMADO -> "Programado"
                                CriterioAnalisis.ALEATORIO -> "Aleatorio"
                                CriterioAnalisis.HISTORIAL_ALERTA -> "Alerta previo"
                                CriterioAnalisis.MANUAL -> "Manual"
                            }
                            FilterChip(
                                selected = uiState.criterioSeleccion == criterio,
                                onClick = { viewModel.onCriterioSeleccionChange(criterio) },
                                label = { Text(etiqueta) },
                            )
                        }
                    }
                }

                AppCard {
                    SectionLabel(texto = "Captura de parámetros (RF-29 / RN-25)")
                    OutlinedButton(
                        onClick = ::alPulsarEscanear,
                        enabled = !procesandoOcr,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        if (procesandoOcr) {
                            CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text("📷 Escanear ticket con cámara")
                        }
                    }
                    Text(
                        text = when {
                            procesandoOcr -> "Leyendo ticket…"
                            uiState.origenDato == OrigenDatoAnalisis.OCR_COMPROBANTE -> "Origen: escaneo OCR — revisá cada valor antes de guardar"
                            else -> "Origen: ingreso manual (siempre disponible abajo)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoSecundario,
                    )
                    HorizontalDivider()

                    CampoNumerico(
                        etiqueta = "Densidad",
                        valor = uiState.densidadTexto,
                        onValueChange = viewModel::onDensidadChange,
                        advertencia = advertenciaDeRango(uiState.densidad, rangosCalidad.densidad),
                    )
                    CampoNumerico(
                        etiqueta = "Grasa (%)",
                        valor = uiState.grasaTexto,
                        onValueChange = viewModel::onGrasaChange,
                        advertencia = advertenciaDeRango(uiState.grasa, rangosCalidad.grasa),
                    )
                    CampoNumerico(
                        etiqueta = "Proteína (%)",
                        valor = uiState.proteinaTexto,
                        onValueChange = viewModel::onProteinaChange,
                        advertencia = advertenciaDeRango(uiState.proteina, rangosCalidad.proteina),
                    )
                    CampoNumerico(
                        etiqueta = "Lactosa (%)",
                        valor = uiState.lactosaTexto,
                        onValueChange = viewModel::onLactosaChange,
                        advertencia = advertenciaDeRango(uiState.lactosa, rangosCalidad.lactosa),
                    )
                    CampoNumerico(
                        etiqueta = "Temperatura (°C)",
                        valor = uiState.temperaturaTexto,
                        onValueChange = viewModel::onTemperaturaChange,
                        advertencia = advertenciaDeRango(uiState.temperatura, rangosCalidad.temperatura),
                    )
                    CampoNumerico(
                        etiqueta = "pH",
                        valor = uiState.phTexto,
                        onValueChange = viewModel::onPhChange,
                        advertencia = advertenciaDeRango(uiState.ph, rangosCalidad.ph),
                    )
                    CampoNumerico(
                        etiqueta = "Agua añadida (%)",
                        valor = uiState.porcentajeAguaTexto,
                        onValueChange = viewModel::onPorcentajeAguaChange,
                        advertencia = advertenciaDeAguaAnadida(uiState.porcentajeAgua),
                    )
                }

                AppCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Comprobante firmado por el productor (RN-26)")
                            Text("Verificación de conformidad en campo", style = MaterialTheme.typography.bodySmall, color = TextoSecundario)
                        }
                        Switch(
                            checked = uiState.firmaProductorPresente,
                            onCheckedChange = { viewModel.onFirmaProductorChange(it) },
                        )
                    }
                }

                uiState.mensajeError?.let { error ->
                    Text(text = error, color = RojoAlerta, style = MaterialTheme.typography.bodyMedium)
                }

                Button(
                    onClick = { viewModel.onGuardarClick() },
                    enabled = !uiState.guardando,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VerdeOscuro, contentColor = Color.White),
                ) {
                    Text(if (uiState.guardando) "Evaluando…" else "Guardar y evaluar análisis")
                }
            }
        }
    }
}

/** `null` si [valor] es nulo (campo vacío, no hay nada que advertir todavía) o está dentro de [rango]. */
private fun advertenciaDeRango(valor: Double?, rango: ClosedRange<Double>): String? {
    if (valor == null || valor in rango) return null
    return "Fuera del rango esperado (${rango.start}–${rango.endInclusive})"
}

/** El único valor "normal" es 0 — cualquier otro es indicio de adulteración (RF-13), no un simple fuera de rango. */
private fun advertenciaDeAguaAnadida(valor: Double?): String? = when {
    valor == null -> null
    valor < 0.0 -> "Valor inválido"
    valor > 0.0 -> "Indicio de adulteración — se rechazará o sancionará al guardar"
    else -> null
}

@Composable
private fun CampoNumerico(
    etiqueta: String,
    valor: String,
    onValueChange: (String) -> Unit,
    advertencia: String? = null,
) {
    Column {
        OutlinedTextField(
            value = valor,
            onValueChange = onValueChange,
            label = { Text(etiqueta) },
            singleLine = true,
            isError = advertencia != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        advertencia?.let {
            Text(text = it, color = RojoAlerta, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

@Composable
private fun ResultadoAnalisisContent(
    resultado: ResultadoAnalisis,
    sancion: ResultadoSancion?,
    advertenciaEstado: String?,
    alVolver: () -> Unit,
) {
    val (color, titulo, detalle) = when (resultado) {
        is ResultadoAnalisis.Normal -> Triple(
            VerdeOscuro,
            "Calidad normal",
            "grasa ${resultado.grasa}% · proteína ${resultado.proteina}% · lactosa ${resultado.lactosa}% · temp ${resultado.temperatura}°C · pH ${resultado.ph}",
        )
        is ResultadoAnalisis.FueraDeRango -> Triple(
            RojoAlerta,
            "Entrega rechazada automáticamente",
            "${resultado.motivo} · valor medido ${resultado.valorMedido}",
        )
        is ResultadoAnalisis.Adulterada -> Triple(AmbarPendiente, "Adulteración detectada", resultado.indicio)
    }

    AppCard {
        SectionLabel(texto = "Resultado")
        Text(text = titulo, style = MaterialTheme.typography.titleMedium, color = color)
        Text(text = detalle, style = MaterialTheme.typography.bodyMedium)
    }

    sancion?.let { SancionAplicadaCard(sancion = it) }

    advertenciaEstado?.let { advertencia ->
        AppCard {
            SectionLabel(texto = "Requiere revisión manual (RN-20)")
            Text(text = advertencia, style = MaterialTheme.typography.bodyMedium, color = RojoAlerta)
        }
    }

    Button(
        onClick = alVolver,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = VerdeOscuro, contentColor = Color.White),
    ) {
        Text("Volver")
    }
}

@Composable
private fun SancionAplicadaCard(sancion: ResultadoSancion) {
    val (color, mensaje) = when (sancion) {
        is ResultadoSancion.ReducirPrecioSemanal ->
            AmbarPendiente to "Primera adulteración: la entrega se acepta, pero se reduce el precio de toda la semana del proveedor."
        is ResultadoSancion.RetirarYMultar ->
            RojoAlerta to "Segunda adulteración detectada: proveedor retirado del padrón + multa de S/ ${"%.2f".format(sancion.montoMulta)}."
        is ResultadoSancion.RetirarInmediato ->
            RojoAlerta to "Adulteración ≥ 5%: proveedor retirado del padrón de inmediato, sin sanción progresiva."
    }
    AppCard {
        SectionLabel(texto = "Sanción aplicada (RF-19)")
        Text(text = mensaje, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}
