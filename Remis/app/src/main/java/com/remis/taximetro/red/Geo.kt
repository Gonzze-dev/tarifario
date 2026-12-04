package com.remis.taximetro.red

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class TipoLugar {
    /** Dirección con número que está en el mapa. */
    DIRECCION,
    /** Una calle entera: hay que tocar en el mapa la cuadra exacta. */
    CALLE,
    /** Barrio, hospital, escuela, comercio… */
    LUGAR,
    /** Guardado por el usuario en "Mis lugares". */
    GUARDADO,
}

/** Rectángulo en el mapa (para acercar el mapa a una calle). */
data class Caja(val oeste: Double, val sur: Double, val este: Double, val norte: Double)

/** Un lugar en el mapa, con el nombre corto para mostrar ("San Martín 650"). */
data class Lugar(
    val lat: Double,
    val lon: Double,
    val nombre: String,
    val tipo: TipoLugar = TipoLugar.DIRECCION,
    val calle: String? = null,
    val numero: Int? = null,
    val caja: Caja? = null,
    /** Aclaración para mostrar debajo del nombre en las sugerencias. */
    val detalle: String? = null,
)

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
 * Sugerencias de direcciones mientras se escribe (Photon), dirección de un punto tocado (Nominatim) y rutas (OSRM).
 * Todos son servidores públicos y gratis de OpenStreetMap. Photon está hecho para sugerir mientras se escribe
 * (Nominatim no lo permite); igual se espacian las consultas y se guardan en caché.
 *
 * En Gualeguaychú casi ninguna casa tiene el número cargado en OpenStreetMap (ni en el callejero oficial),
 * así que cuando se escribe "calle número" y el número no está, se propone la calle para tocar la cuadra en el mapa.
 */
class Geo(
    private val userAgent: String,
    private val descargar: suspend (url: String, userAgent: String) -> String = ::descargarHttp,
    reloj: () -> Long = System::currentTimeMillis,
    esperar: suspend (Long) -> Unit = { delay(it) },
) {
    private val limitePhoton = Limitador(500, reloj, esperar)
    private val limiteNominatim = Limitador(1100, reloj, esperar)
    private val cacheSugerencias = Cache<String, List<Lugar>>(80)
    private val cacheDirecciones = Cache<String, String?>(100)

    suspend fun sugerencias(texto: String): List<Lugar> {
        val q = texto.trim()
        if (q.length < 3) return emptyList()
        val clave = normalizar(q)
        cacheSugerencias[clave]?.let { return it }

        val (calle, numero) = separarAltura(q)
        var lugares = parsearPhoton(limitePhoton.turno { descargar(urlPhoton(q), userAgent) })
        // Con número y sin la calle entre los resultados: se busca la calle sola.
        if (numero != null && lugares.none { it.tipo == TipoLugar.CALLE } && lugares.none { esLaDireccion(it, calle, numero) }) {
            lugares = lugares + parsearPhoton(limitePhoton.turno { descargar(urlPhoton(calle), userAgent) })
        }
        val resultado = armarSugerencias(lugares, calle, numero)
        cacheSugerencias[clave] = resultado
        return resultado
    }

    /** Dirección más cercana a un punto del mapa, o null si no hay ninguna. */
    suspend fun direccion(lat: Double, lon: Double): String? {
        val clave = "%.5f,%.5f".format(Locale.US, lat, lon)
        if (cacheDirecciones.contiene(clave)) return cacheDirecciones[clave]
        val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&addressdetails=1&zoom=18" +
            "&accept-language=es&lat=${"%.6f".format(Locale.US, lat)}&lon=${"%.6f".format(Locale.US, lon)}"
        val nombre = parsearDireccion(limiteNominatim.turno { descargar(url, userAgent) })
        cacheDirecciones[clave] = nombre
        return nombre
    }

    suspend fun ruta(desde: Lugar, hasta: Lugar): Ruta {
        val coords = "%.6f,%.6f;%.6f,%.6f".format(Locale.US, desde.lon, desde.lat, hasta.lon, hasta.lat)
        val url = "https://router.project-osrm.org/route/v1/driving/$coords?overview=full&geometries=geojson"
        return parsearRuta(descargar(url, userAgent))
    }

    private fun urlPhoton(q: String) =
        "https://photon.komoot.io/api/?limit=10" +
            "&lat=${Zona.CENTRO_LAT}&lon=${Zona.CENTRO_LON}" +
            "&bbox=${Zona.OESTE},${Zona.SUR},${Zona.ESTE},${Zona.NORTE}" +
            "&q=" + URLEncoder.encode(q, "UTF-8")

    companion object {
        /** "Molinari 1865" → ("Molinari", 1865); "25 de Mayo" → ("25 de Mayo", null). */
        fun separarAltura(texto: String): Pair<String, Int?> {
            val m = Regex("""^(.+?)\s+(\d{1,5})\s*$""").find(texto.trim()) ?: return texto.trim() to null
            return m.groupValues[1].trim() to m.groupValues[2].toInt()
        }

        /** Sin acentos, minúsculas y sin signos: "Martín" y "martin" coinciden. */
        fun normalizar(s: String): String =
            Normalizer.normalize(s, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9 ]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        /** Cada palabra escrita es el comienzo de alguna palabra del nombre: "moli 18" coincide con "Molinari 1865". */
        fun coincide(texto: String, nombre: String): Boolean {
            val palabras = normalizar(texto).split(' ').filter { it.isNotEmpty() }
            if (palabras.isEmpty()) return false
            val delNombre = normalizar(nombre).split(' ')
            return palabras.all { p -> delNombre.any { it.startsWith(p) } }
        }

        private fun esLaDireccion(l: Lugar, calle: String, numero: Int) =
            l.tipo == TipoLugar.DIRECCION && l.numero == numero && l.calle != null && normalizar(l.calle) == normalizar(calle)

        /**
         * Ordena las sugerencias. Si se escribió un número: primero la dirección exacta si está; si no, las calles
         * con ese nombre, avisando que hay que tocar la cuadra. Se descartan direcciones con otros números.
         */
        fun armarSugerencias(lugares: List<Lugar>, calle: String, numero: Int?): List<Lugar> {
            val unicos = lugares.distinctBy { it.nombre }
            if (numero == null) return unicos
            val exactas = unicos.filter { esLaDireccion(it, calle, numero) }
            val calles = unicos.filter { it.tipo == TipoLugar.CALLE }.map {
                if (exactas.isEmpty()) {
                    it.copy(numero = numero, detalle = "No está el $numero en el mapa: elegila y tocá la cuadra")
                } else {
                    it
                }
            }
            val otros = unicos.filter { it.tipo == TipoLugar.LUGAR }
            return exactas + calles + otros
        }

        fun parsearPhoton(json: String): List<Lugar> {
            val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
            return (0 until features.length()).mapNotNull { i ->
                val f = features.getJSONObject(i)
                val c = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
                val lon = c.optDouble(0)
                val lat = c.optDouble(1)
                if (lat.isNaN() || lon.isNaN() || !Zona.contiene(lat, lon)) return@mapNotNull null
                val p = f.optJSONObject("properties") ?: return@mapNotNull null
                val tipo = p.optString("type")
                if (tipo in setOf("city", "county", "state", "country")) return@mapNotNull null
                val nombre = p.optString("name").ifBlank { null }
                val calle = p.optString("street").ifBlank { null }
                val altura = p.optString("housenumber").ifBlank { null }
                val numero = altura?.takeWhile(Char::isDigit)?.toIntOrNull()
                val caja = p.optJSONArray("extent")?.takeIf { it.length() == 4 }?.let { a ->
                    Caja(
                        oeste = min(a.getDouble(0), a.getDouble(2)),
                        sur = min(a.getDouble(1), a.getDouble(3)),
                        este = max(a.getDouble(0), a.getDouble(2)),
                        norte = max(a.getDouble(1), a.getDouble(3)),
                    )
                }
                when {
                    tipo == "street" && nombre != null ->
                        Lugar(lat, lon, nombre, TipoLugar.CALLE, calle = nombre, caja = caja)
                    altura != null && calle != null -> Lugar(
                        lat, lon,
                        nombre = if (nombre != null) "$nombre ($calle $altura)" else "$calle $altura",
                        tipo = if (nombre != null) TipoLugar.LUGAR else TipoLugar.DIRECCION,
                        calle = calle,
                        numero = numero,
                    )
                    (tipo == "locality" || tipo == "district") && nombre != null ->
                        Lugar(lat, lon, "$nombre (barrio)", TipoLugar.LUGAR, caja = caja)
                    nombre != null ->
                        Lugar(lat, lon, if (calle != null) "$nombre ($calle)" else nombre, TipoLugar.LUGAR, calle = calle)
                    else -> null
                }
            }
        }

        fun parsearDireccion(json: String): String? {
            val o = JSONObject(json)
            if (o.has("error")) return null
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
                else -> o.optString("display_name").split(",").take(2).joinToString(",").trim().ifBlank { null }
            }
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
    val sinInternet = "Sin internet. El presupuesto necesita conexión; el taxímetro funciona igual."
    val con = try {
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept-Language", "es")
        }
    } catch (e: IOException) {
        throw ErrorGeo(sinInternet)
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
        throw ErrorGeo(sinInternet)
    } finally {
        con.disconnect()
    }
}
