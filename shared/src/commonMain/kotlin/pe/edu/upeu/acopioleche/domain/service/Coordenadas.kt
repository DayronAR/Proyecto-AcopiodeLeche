package pe.edu.upeu.acopioleche.domain.service

import kotlin.math.round

/**
 * Redondea a 6 decimales — misma precisión que `decimal(9,6)` en el backend (columnas
 * latitud/longitud de proveedores, centros_acopio, acopiadores, paradas_ruta en acopio-webvj).
 * 6 decimales ya son ~11cm de resolución; guardar más no gana exactitud real, solo arrastra el
 * ruido de punto flotante del GPS o del mapa.
 */
fun redondearCoordenada(valor: Double): Double = round(valor * 1_000_000.0) / 1_000_000.0
