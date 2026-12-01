package com.remis.taximetro.red

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Un lugar en el mapa, con el nombre corto para mostrar ("San Martín 650"). */
data class Lugar(val lat: Double, val lon: Double, val nombre: String)

/** Ruta por calles (respeta las manos). */
data class Ruta(val metros: Double, val segundos: Double, val puntos: List<Pair<Double, Double>>)

/** Error para mostrar tal cual en pantalla. */
class ErrorGeo(mensaje: String) : Exception(mensaje)

/** Zona de búsqueda: Gualeguaychú y alrededores. */
object Zona {
    const val CENTRO_LAT = -33.0094
    const val CENTRO_LON = -58.5172
    const val OESTE = -58.60
    const val ESTE = -58.43
    const val NORTE = -32.95
    const val SUR = -33.06

    fun contiene(lat: Double, lon: Double) = lat in SUR..NORTE && lon in OESTE..ESTE
}

/**
 * Direcciones (Nominatim) y rutas (OSRM), servidores públicos y gratis de OpenStreetMap.
 * Nominatim pide: como mucho 1 consulta por segundo, un User-Agent propio y no repetir consultas (caché).
 */
class Geo(
    private val userAgent: String,
    private val descargar: suspend (url: String, userAgent: String) -> String = ::descargarHttp,
    reloj: () -> Long = System::currentTimeMillis,
    esperar: suspend (Long) -> Unit = { delay(it) },
) {
    private val limitador = Limitador(1100, reloj, esperar)
    private val cacheBusquedas = Cache<String, List<Lugar>>(50)
    private val cacheDirecciones = Cache<String, String?>(100)

    suspend fun buscar(texto: String): List<Lugar> {
        val q = texto.trim()
        if (q.isEmpty()) return emptyList()
        cacheBusquedas[q.lowercase(Locale.ROOT)]?.let { return it }
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&limit=8" +
            "&countrycodes=ar&accept-language=es&bounded=1" +
            "&viewbox=${Zona.OESTE},${Zona.NORTE},${Zona.ESTE},${Zona.SUR}" +
            "&q=" + URLEncoder.encode(q, "UTF-8")
        val lugares = parsearBusqueda(limitador.turno { descargar(url, userAgent) })
        cacheBusquedas[q.lowercase(Locale.ROOT)] = lugares
        return lugares
    }

    /** Dirección más cercana a un punto del mapa, o null si no hay ninguna. */
    suspend fun direccion(lat: Double, lon: Double): String? {
        val clave = "%.5f,%.5f".format(Locale.US, lat, lon)
        if (cacheDirecciones.contiene(clave)) return cacheDirecciones[clave]
        val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&addressdetails=1&zoom=18" +
            "&accept-language=es&lat=${"%.6f".format(Locale.US, lat)}&lon=${"%.6f".format(Locale.US, lon)}"
        val nombre = parsearDireccion(limitador.turno { descargar(url, userAgent) })
        cacheDirecciones[clave] = nombre
        return nombre
    }

    suspend fun ruta(desde: Lugar, hasta: Lugar): Ruta {
        val coords = "%.6f,%.6f;%.6f,%.6f".format(Locale.US, desde.lon, desde.lat, hasta.lon, hasta.lat)
        val url = "https://router.project-osrm.org/route/v1/driving/$coords?overview=full&geometries=geojson"
        return parsearRuta(descargar(url, userAgent))
    }

    companion object {
        fun parsearBusqueda(json: String): List<Lugar> {
            val arr = JSONArray(json)
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val lat = o.optString("lat").toDoubleOrNull() ?: return@mapNotNull null
                val lon = o.optString("lon").toDoubleOrNull() ?: return@mapNotNull null
                if (!Zona.contiene(lat, lon)) return@mapNotNull null
                Lugar(lat, lon, nombreCorto(o))
            }.distinctBy { it.nombre }
        }

        fun parsearDireccion(json: String): String? {
            val o = JSONObject(json)
            if (o.has("error")) return null
            return nombreCorto(o)
        }

        fun parsearRuta(json: String): Ruta {
            val o = JSONObject(json)
            if (o.optString("code") != "Ok") throw ErrorGeo("No se encontró una ruta por calles entre esos dos puntos.")
            val r = o.getJSONArray("routes").getJSONObject(0)
            val coords = r.getJSONObject("geometry").getJSONArray("coordinates")
            val puntos = (0 until coords.length()).map {
                val c = coords.getJSONArray(it)
                c.getDouble(1) to c.getDouble(0) // OSRM da [lon, lat]
            }
            return Ruta(r.getDouble("distance"), r.getDouble("duration"), puntos)
        }

        /** "San Martín 650" si hay calle y número; si no, el nombre del lugar o lo primero de la dirección. */
        private fun nombreCorto(o: JSONObject): String {
            val a = o.optJSONObject("address")
            val calle = a?.let {
                listOf("road", "pedestrian", "footway", "path").firstNotNullOfOrNull { k -> it.optString(k).ifBlank { null } }
            }
            val numero = a?.optString("house_number")?.ifBlank { null }
            val nombre = o.optString("name").ifBlank { null }
            return when {
                calle != null && numero != null -> "$calle $numero"
                nombre != null && calle != null && nombre != calle -> "$nombre ($calle)"
                nombre != null -> nombre
                calle != null -> calle
                else -> o.optString("display_name").split(",").take(2).joinToString(",").trim()
            }
        }
    }
}

/** Deja pasar una consulta a la vez, separadas al menos [intervaloMs]. */
class Limitador(
    private val intervaloMs: Long,
    private val reloj: () -> Long,
    private val esperar: suspend (Long) -> Unit,
) {
    private val mutex = Mutex()
    private var ultima = Long.MIN_VALUE / 2

    suspend fun <T> turno(bloque: suspend () -> T): T = mutex.withLock {
        val falta = ultima + intervaloMs - reloj()
        if (falta > 0) esperar(falta)
        try {
            bloque()
        } finally {
            ultima = reloj()
        }
    }
}

/** Caché chica: cuando se llena, se olvida lo más viejo. */
class Cache<K, V>(private val maximo: Int) {
    private val mapa = object : LinkedHashMap<K, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?) = size > maximo
    }

    @Synchronized operator fun get(k: K): V? = mapa[k]
    @Synchronized operator fun set(k: K, v: V) { mapa[k] = v }
    @Synchronized fun contiene(k: K) = mapa.containsKey(k)
}

private suspend fun descargarHttp(url: String, userAgent: String): String = withContext(Dispatchers.IO) {
    val con = try {
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept-Language", "es")
        }
    } catch (e: IOException) {
        throw ErrorGeo("Sin internet. El presupuesto necesita conexión; el taxímetro funciona igual.")
    }
    try {
        when (val codigo = con.responseCode) {
            200 -> con.inputStream.bufferedReader().use { it.readText() }
            429 -> throw ErrorGeo("Demasiadas búsquedas seguidas. Esperá unos segundos y probá de nuevo.")
            // OSRM responde 400 con un JSON cuando no hay ruta: se analiza igual.
            400 -> con.errorStream?.bufferedReader()?.use { it.readText() } ?: throw ErrorGeo("Pedido inválido.")
            else -> throw ErrorGeo("El servidor de mapas no responde (error $codigo). Probá más tarde.")
        }
    } catch (e: IOException) {
        throw ErrorGeo("Sin internet. El presupuesto necesita conexión; el taxímetro funciona igual.")
    } finally {
        con.disconnect()
    }
}
