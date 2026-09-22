package pe.edu.upeu.acopioleche.ocr

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Crea el `content://` Uri (vía [FileProvider]) donde la cámara va a escribir la foto del ticket. */
fun crearUriParaFotoTicket(context: Context): Uri {
    val directorio = File(context.cacheDir, "tickets-ocr").apply { mkdirs() }
    val archivo = File(directorio, "ticket-${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", archivo)
}

/**
 * Reconocimiento de texto on-device (ML Kit, modelo Latin embebido en el APK — no el artefacto
 * de Play Services que descarga el modelo la primera vez). Funciona sin conexión desde la
 * primera apertura, igual que el resto de la app.
 */
suspend fun reconocerTextoDeTicket(context: Context, uri: Uri): String {
    val imagen = InputImage.fromFilePath(context, uri)
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    return suspendCancellableCoroutine { continuacion ->
        recognizer.process(imagen)
            .addOnSuccessListener { visionText -> continuacion.resume(visionText.text) }
            .addOnFailureListener { error -> continuacion.resumeWithException(error) }
    }
}
