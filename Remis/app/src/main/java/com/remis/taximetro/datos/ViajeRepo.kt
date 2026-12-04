package com.remis.taximetro.datos

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.remis.taximetro.calculo.Fase
import com.remis.taximetro.calculo.Instantanea
import com.remis.taximetro.calculo.Punto
import kotlinx.coroutines.flow.first

private val Context.almacenViaje by preferencesDataStore(name = "viaje_en_curso", corruptionHandler = archivoDanado())

/** Un viaje sin terminar guardado en el teléfono, y cuándo se guardó por última vez. */
data class ViajeGuardado(val instantanea: Instantanea, val guardadoMs: Long)

/** Guarda el viaje en curso para poder continuarlo si la app se cierra o el celular se reinicia. */
class ViajeRepo(context: Context) {
    private val almacen = context.applicationContext.almacenViaje

    suspend fun leer(): ViajeGuardado? = runCatching { almacen.data.first().aViajeGuardado() }.getOrNull()

    suspend fun guardar(i: Instantanea, ahoraMs: Long) {
        almacen.edit { it.escribir(i, ahoraMs) }
    }

    suspend fun borrar() {
        almacen.edit { it.clear() }
    }
}

internal object ClavesViaje {
    val INICIO = longPreferencesKey("inicio_ms")
    val FASE = stringPreferencesKey("fase")
    val TERMINADO = longPreferencesKey("terminado_ms")
    val METROS = doublePreferencesKey("metros")
    val ULTIMO_TIEMPO = longPreferencesKey("ultimo_tiempo_ms")
    val ULTIMA_SENAL = longPreferencesKey("ultima_senal_ms")
    val VELOCIDAD = doublePreferencesKey("velocidad_ms")
    val ULTIMO_MOVIMIENTO = longPreferencesKey("ultimo_movimiento_ms")
    val ESPERA_ACUM = longPreferencesKey("espera_acum_ms")
    val ESPERANDO_DESDE = longPreferencesKey("esperando_desde_ms")
    val PARADO_DESDE = longPreferencesKey("parado_desde_ms")
    val GUARDADO = longPreferencesKey("guardado_ms")
}

/** Claves de un punto guardado con un prefijo ("ancla_", "previo_"). */
private class ClavesPunto(prefijo: String) {
    val tiempo = longPreferencesKey("${prefijo}t")
    val lat = doublePreferencesKey("${prefijo}lat")
    val lon = doublePreferencesKey("${prefijo}lon")
    val precision = floatPreferencesKey("${prefijo}precision")
    val velocidad = floatPreferencesKey("${prefijo}velocidad")
}

private val ANCLA = ClavesPunto("ancla_")
private val PREVIO = ClavesPunto("previo_")

private fun <T> MutablePreferences.poner(clave: Preferences.Key<T>, valor: T?) {
    if (valor == null) remove(clave) else this[clave] = valor
}

private fun MutablePreferences.ponerPunto(c: ClavesPunto, p: Punto?) {
    poner(c.tiempo, p?.tiempoMs)
    poner(c.lat, p?.lat)
    poner(c.lon, p?.lon)
    poner(c.precision, p?.precisionM)
    poner(c.velocidad, p?.velocidadMs)
}

private fun Preferences.leerPunto(c: ClavesPunto): Punto? {
    val t = this[c.tiempo] ?: return null
    return Punto(t, this[c.lat] ?: return null, this[c.lon] ?: return null, this[c.precision], this[c.velocidad])
}

internal fun MutablePreferences.escribir(i: Instantanea, ahoraMs: Long) {
    escribir(i.tarifa) // mismas claves que la configuración, en otro archivo
    this[ClavesViaje.INICIO] = i.inicioMs
    this[ClavesViaje.FASE] = i.fase.name
    poner(ClavesViaje.TERMINADO, i.terminadoMs)
    this[ClavesViaje.METROS] = i.metros
    ponerPunto(ANCLA, i.ancla)
    ponerPunto(PREVIO, i.previo)
    poner(ClavesViaje.ULTIMO_TIEMPO, i.ultimoTiempoMs)
    this[ClavesViaje.ULTIMA_SENAL] = i.ultimaSenalMs
    poner(ClavesViaje.VELOCIDAD, i.velocidadMs)
    poner(ClavesViaje.ULTIMO_MOVIMIENTO, i.ultimoMovimientoMs)
    this[ClavesViaje.ESPERA_ACUM] = i.esperaAcumMs
    poner(ClavesViaje.ESPERANDO_DESDE, i.esperandoDesdeMs)
    poner(ClavesViaje.PARADO_DESDE, i.paradoDesdeMs)
    this[ClavesViaje.GUARDADO] = ahoraMs
}

/** Null si no hay viaje guardado o lo guardado está incompleto. */
internal fun Preferences.aViajeGuardado(): ViajeGuardado? {
    val inicio = this[ClavesViaje.INICIO] ?: return null
    val fase = Fase.entries.firstOrNull { it.name == this[ClavesViaje.FASE] } ?: return null
    val instantanea = Instantanea(
        tarifa = aTarifa(),
        inicioMs = inicio,
        fase = fase,
        terminadoMs = this[ClavesViaje.TERMINADO],
        metros = this[ClavesViaje.METROS] ?: return null,
        ancla = leerPunto(ANCLA),
        previo = leerPunto(PREVIO),
        ultimoTiempoMs = this[ClavesViaje.ULTIMO_TIEMPO],
        ultimaSenalMs = this[ClavesViaje.ULTIMA_SENAL] ?: inicio,
        velocidadMs = this[ClavesViaje.VELOCIDAD],
        ultimoMovimientoMs = this[ClavesViaje.ULTIMO_MOVIMIENTO],
        esperaAcumMs = this[ClavesViaje.ESPERA_ACUM] ?: 0L,
        esperandoDesdeMs = this[ClavesViaje.ESPERANDO_DESDE],
        paradoDesdeMs = this[ClavesViaje.PARADO_DESDE],
    )
    return ViajeGuardado(instantanea, this[ClavesViaje.GUARDADO] ?: inicio)
}
