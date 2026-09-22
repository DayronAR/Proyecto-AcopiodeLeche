package pe.edu.upeu.acopioleche.ui.mapa

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.MapEventsOverlay

/** Un punto mostrado en [MapaOsmView]: proveedor, centro, parada, etc. */
data class PuntoMapa(
    val id: String,
    val etiqueta: String,
    val latitud: Double,
    val longitud: Double,
)

// Huata, Puno — mismo centro por defecto que el mapa de la web (resources/views/components/mapa.blade.php)
// cuando no hay ningún punto que mostrar todavía.
private const val CENTRO_POR_DEFECTO_LAT = -15.75
private const val CENTRO_POR_DEFECTO_LNG = -69.95
private const val ZOOM_UN_PUNTO = 15.0
private const val ZOOM_SIN_PUNTOS = 12.0

/**
 * Mapa reutilizable basado en osmdroid (OpenStreetMap, sin API key — mismo proveedor de tiles
 * que la web). Envuelve un `MapView` de Android View system con [AndroidView] porque osmdroid no
 * tiene una versión Compose nativa.
 *
 * Solo cachea en disco los mosaicos que el usuario efectivamente ve al navegar el mapa (comportamiento
 * por defecto de osmdroid) — este composable nunca dispara una descarga ni un pre-cacheo de región.
 *
 * @param puntos marcadores a mostrar; tocar uno muestra su [PuntoMapa.etiqueta] (título del marcador).
 * @param alTocarMapa si no es null, habilita el modo "seleccionar": tocar el mapa dispara este
 *   callback con la coordenada tocada, en vez de mostrar los `puntos` como fijos. Pensado para un
 *   único punto editable (ver ProveedorFormDialog).
 * @param ajustarVistaATodosLosPuntos si es true, la primera vez que `puntos` no está vacío ajusta
 *   el zoom para que todos entren en pantalla (mapa de todos los proveedores); si es false, centra
 *   una sola vez en el primer punto (o en el centro por defecto) sin volver a moverse.
 */
@Composable
fun MapaOsmView(
    modifier: Modifier = Modifier,
    puntos: List<PuntoMapa> = emptyList(),
    alTocarMapa: ((latitud: Double, longitud: Double) -> Unit)? = null,
    ajustarVistaATodosLosPuntos: Boolean = false,
) {
    val vistaAjustada = remember { mutableStateOf(false) }

    AndroidView(
        modifier = modifier,
        factory = { contexto ->
            MapView(contexto).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                val primerPunto = puntos.firstOrNull()
                controller.setZoom(if (primerPunto != null) ZOOM_UN_PUNTO else ZOOM_SIN_PUNTOS)
                controller.setCenter(
                    if (primerPunto != null) {
                        GeoPoint(primerPunto.latitud, primerPunto.longitud)
                    } else {
                        GeoPoint(CENTRO_POR_DEFECTO_LAT, CENTRO_POR_DEFECTO_LNG)
                    },
                )
            }
        },
        update = { mapa ->
            mapa.overlays.clear()

            puntos.forEach { punto ->
                mapa.overlays.add(
                    Marker(mapa).apply {
                        position = GeoPoint(punto.latitud, punto.longitud)
                        title = punto.etiqueta
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    },
                )
            }

            if (alTocarMapa != null) {
                mapa.overlays.add(
                    MapEventsOverlay(
                        object : MapEventsReceiver {
                            override fun singleTapConfirmedHelper(punto: GeoPoint): Boolean {
                                alTocarMapa(punto.latitude, punto.longitude)
                                return true
                            }

                            override fun longPressHelper(punto: GeoPoint): Boolean = false
                        },
                    ),
                )
            }

            if (ajustarVistaATodosLosPuntos && !vistaAjustada.value && puntos.size > 1) {
                mapa.zoomToBoundingBox(
                    BoundingBox.fromGeoPoints(puntos.map { GeoPoint(it.latitud, it.longitud) }),
                    false,
                    100,
                )
                vistaAjustada.value = true
            }

            mapa.invalidate()
        },
        onRelease = { mapa -> mapa.onDetach() },
    )
}
