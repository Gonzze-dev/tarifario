package com.remis.taximetro.datos

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.remis.taximetro.red.Lugar
import com.remis.taximetro.red.TipoLugar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.almacenLugares by preferencesDataStore(name = "lugares", corruptionHandler = archivoDanado())
private val LISTA = stringPreferencesKey("lista")

/**
 * "Mis lugares": puntos guardados con un nombre (la casa, clientes frecuentes). Como en Gualeguaychú casi ninguna
 * dirección tiene el número cargado en el mapa, se marcan una vez tocando el mapa y después aparecen al escribir.
 */
class LugaresRepo(context: Context) {
    private val almacen = context.applicationContext.almacenLugares

    /** Si no se puede leer el archivo, la lista queda vacía en lugar de cerrar la app (que incluye el taxímetro). */
    val lugares: Flow<List<Lugar>> = almacen.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { desdeJson(it[LISTA]) }

    /** Guarda el lugar; si ya había uno con el mismo nombre, lo reemplaza. */
    suspend fun guardar(nombre: String, lat: Double, lon: Double) {
        val limpio = nombre.trim()
        almacen.edit {
            val actuales = desdeJson(it[LISTA]).filterNot { l -> l.nombre.equals(limpio, ignoreCase = true) }
            it[LISTA] = aJson(listOf(Lugar(lat, lon, limpio, TipoLugar.GUARDADO)) + actuales)
        }
    }

    suspend fun borrar(nombre: String) {
        almacen.edit { it[LISTA] = aJson(desdeJson(it[LISTA]).filterNot { l -> l.nombre == nombre }) }
    }

    companion object {
        fun aJson(lugares: List<Lugar>): String = JSONArray().apply {
            lugares.forEach { put(JSONObject().put("nombre", it.nombre).put("lat", it.lat).put("lon", it.lon)) }
        }.toString()

        fun desdeJson(texto: String?): List<Lugar> {
            if (texto.isNullOrBlank()) return emptyList()
            return runCatching {
                val a = JSONArray(texto)
                (0 until a.length()).map {
                    val o = a.getJSONObject(it)
                    Lugar(o.getDouble("lat"), o.getDouble("lon"), o.getString("nombre"), TipoLugar.GUARDADO)
                }
            }.getOrDefault(emptyList())
        }
    }
}
