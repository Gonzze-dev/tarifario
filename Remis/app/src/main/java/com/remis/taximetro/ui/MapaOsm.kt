package com.remis.taximetro.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.remis.taximetro.red.Enfoque
import com.remis.taximetro.red.Lugar
import com.remis.taximetro.red.Ruta
import com.remis.taximetro.red.Zona
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

/** Mapa de OpenStreetMap (gratis, sin clave) con origen, destino y la ruta. Tocar el mapa llama a [onTocar]. */
@Composable
fun MapaOsm(
    desde: Lugar?,
    hasta: Lugar?,
    ruta: Ruta?,
    enfoque: Enfoque?,
    onTocar: (lat: Double, lon: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val alTocar by rememberUpdatedState(onTocar)
    val mapa = remember { crearMapa(context) { lat, lon -> alTocar(lat, lon) } }
    val marcadorDesde = remember { marcador(mapa, "A", 0xFF2E7D32.toInt()) }
    val marcadorHasta = remember { marcador(mapa, "B", 0xFFC62828.toInt()) }
    val linea = remember {
        Polyline(mapa).apply {
            outlinePaint.color = 0xCC1565C0.toInt()
            outlinePaint.strokeWidth = 12f
            outlinePaint.strokeCap = Paint.Cap.ROUND
        }
    }
    val ultimaRutaEncuadrada = remember { arrayOfNulls<Ruta>(1) }
    val ultimoEnfoque = remember { intArrayOf(0) }

    // El mapa sigue el ciclo de vida de la pantalla (descarga de mosaicos, memoria).
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_RESUME -> mapa.onResume()
                Lifecycle.Event.ON_PAUSE -> mapa.onPause()
                else -> Unit
            }
        }
        ciclo.addObserver(observador)
        onDispose {
            ciclo.removeObserver(observador)
            mapa.onDetach()
        }
    }

    AndroidView(
        factory = { mapa },
        modifier = modifier,
        update = { m ->
            m.overlays.remove(linea)
            m.overlays.remove(marcadorDesde)
            m.overlays.remove(marcadorHasta)
            if (ruta != null) {
                linea.setPoints(ruta.puntos.map { GeoPoint(it.first, it.second) })
                m.overlays.add(linea)
            }
            desde?.let { marcadorDesde.position = GeoPoint(it.lat, it.lon); m.overlays.add(marcadorDesde) }
            hasta?.let { marcadorHasta.position = GeoPoint(it.lat, it.lon); m.overlays.add(marcadorHasta) }

            // Pedido de acercarse a una calle (para tocar la cuadra) o a un lugar elegido.
            if (enfoque != null && enfoque.id != ultimoEnfoque[0]) {
                ultimoEnfoque[0] = enfoque.id
                val caja = enfoque.caja
                m.post {
                    if (caja != null) {
                        m.zoomToBoundingBox(BoundingBox(caja.norte, caja.este, caja.sur, caja.oeste).increaseByScale(1.3f), true)
                    } else {
                        m.controller.animateTo(GeoPoint(enfoque.lat, enfoque.lon), 17.0, 600L)
                    }
                }
            }

            // Al llegar una ruta nueva, se encuadra entera.
            if (ruta != null && ultimaRutaEncuadrada[0] !== ruta && ruta.puntos.size >= 2) {
                ultimaRutaEncuadrada[0] = ruta
                val caja = BoundingBox.fromGeoPoints(ruta.puntos.map { GeoPoint(it.first, it.second) })
                m.post { m.zoomToBoundingBox(caja.increaseByScale(1.25f), true) }
            }
            m.invalidate()
        },
    )
}

@SuppressLint("ClickableViewAccessibility")
private fun crearMapa(context: Context, onTocar: (Double, Double) -> Unit): MapView {
    Configuration.getInstance().apply {
        // OpenStreetMap pide identificar la app; los mosaicos se guardan en la caché de la app.
        userAgentValue = context.packageName
        osmdroidBasePath = File(context.cacheDir, "osmdroid")
        osmdroidTileCache = File(context.cacheDir, "osmdroid/mosaicos")
    }
    return MapView(context).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
        minZoomLevel = 11.0
        maxZoomLevel = 19.0
        controller.setZoom(15.0)
        controller.setCenter(GeoPoint(Zona.CENTRO_LAT, Zona.CENTRO_LON))
        overlays.add(
            MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                    onTocar(p.latitude, p.longitude)
                    return true
                }

                override fun longPressHelper(p: GeoPoint) = false
            }),
        )
        // Dentro de una pantalla que se desplaza: mientras se toca el mapa, el arrastre es del mapa.
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.parent?.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
    }
}

/** Marcador redondo con una letra, dibujado en código (sin imágenes). */
private fun marcador(mapa: MapView, letra: String, color: Int): Marker {
    val d = mapa.resources.displayMetrics.density
    val lado = (36 * d).toInt()
    val bmp = createBitmap(lado, lado)
    Canvas(bmp).apply {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFFFFFFFF.toInt()
        drawCircle(lado / 2f, lado / 2f, lado / 2f, p)
        p.color = color
        drawCircle(lado / 2f, lado / 2f, lado / 2f - 3 * d, p)
        p.color = 0xFFFFFFFF.toInt()
        p.textSize = 18 * d
        p.typeface = Typeface.DEFAULT_BOLD
        p.textAlign = Paint.Align.CENTER
        drawText(letra, lado / 2f, lado / 2f - (p.descent() + p.ascent()) / 2, p)
    }
    return Marker(mapa).apply {
        icon = bmp.toDrawable(mapa.resources)
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        setInfoWindow(null)
        setOnMarkerClickListener { _, _ -> true }
    }
}
