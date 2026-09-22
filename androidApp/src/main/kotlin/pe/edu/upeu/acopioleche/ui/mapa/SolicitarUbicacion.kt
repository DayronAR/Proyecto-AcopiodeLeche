package pe.edu.upeu.acopioleche.ui.mapa

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

/**
 * Botón "Usar mi ubicación" (ProveedorFormDialog): una lectura puntual bajo pedido explícito del
 * usuario, nunca tracking en segundo plano ni al abrir la pantalla.
 *
 * El permiso se pide recién cuando se invoca la función devuelta (el toque del botón), no antes.
 * Si el usuario lo niega, o el GPS no responde, se llama a [alFallar] con un mensaje para mostrar
 * en el formulario — el formulario sigue funcionando con el mapa (tocar para marcar) o los campos
 * de latitud/longitud editables a mano; nunca se bloquea el guardado por esto.
 */
@Composable
fun rememberSolicitarUbicacion(
    alObtenerUbicacion: (latitud: Double, longitud: Double) -> Unit,
    alFallar: (mensaje: String) -> Unit,
): () -> Unit {
    val contexto = LocalContext.current
    val alObtenerUbicacionActual = rememberUpdatedState(alObtenerUbicacion)
    val alFallarActual = rememberUpdatedState(alFallar)

    val clienteUbicacion = remember(contexto) { LocationServices.getFusedLocationProviderClient(contexto) }

    fun solicitarUbicacionActual() {
        val tienePermiso = ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!tienePermiso) {
            alFallarActual.value("Sin permiso de ubicación. Puedes marcar el punto en el mapa o escribir las coordenadas a mano.")
            return
        }

        clienteUbicacion.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token)
            .addOnSuccessListener { ubicacion ->
                if (ubicacion == null) {
                    alFallarActual.value("No se pudo obtener tu ubicación (¿GPS apagado?). Marca el punto en el mapa o escríbelo a mano.")
                } else {
                    alObtenerUbicacionActual.value(ubicacion.latitude, ubicacion.longitude)
                }
            }
            .addOnFailureListener {
                alFallarActual.value("No se pudo obtener tu ubicación. Marca el punto en el mapa o escríbelo a mano.")
            }
    }

    val lanzadorPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { resultado ->
        val concedido = resultado.values.any { it }
        if (concedido) {
            solicitarUbicacionActual()
        } else {
            alFallarActual.value("Permiso de ubicación denegado. Puedes marcar el punto en el mapa o escribir las coordenadas a mano.")
        }
    }

    return {
        val tienePermiso = ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (tienePermiso) {
            solicitarUbicacionActual()
        } else {
            lanzadorPermiso.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
}
