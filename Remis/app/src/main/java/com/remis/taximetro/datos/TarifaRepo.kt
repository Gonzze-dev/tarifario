package com.remis.taximetro.datos

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.remis.taximetro.calculo.ModoEspera
import com.remis.taximetro.calculo.Redondeo
import com.remis.taximetro.calculo.Tarifa
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.almacenTarifa by preferencesDataStore(name = "tarifa", corruptionHandler = archivoDanado())

/** Guarda la tarifa en el teléfono. */
class TarifaRepo(context: Context) {
    private val almacen = context.applicationContext.almacenTarifa

    val tarifa: Flow<Tarifa> = almacen.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.aTarifa() }

    suspend fun guardar(tarifa: Tarifa) {
        almacen.edit { it.escribir(tarifa) }
    }
}

internal object ClavesTarifa {
    val BANDERA = longPreferencesKey("bandera")
    val PRECIO_CUADRA = longPreferencesKey("precio_cuadra")
    val METROS_POR_CUADRA = intPreferencesKey("metros_por_cuadra")
    val MINUTOS_GRATIS = intPreferencesKey("minutos_gratis")
    val MINUTOS_POR_BLOQUE = intPreferencesKey("minutos_por_bloque")
    val PRECIO_BLOQUE = longPreferencesKey("precio_bloque")
    val MODO_ESPERA = stringPreferencesKey("modo_espera")
    val SEGUNDOS_PARADO = intPreferencesKey("segundos_parado")
    val CORTAR_ESPERA_AL_ANDAR = booleanPreferencesKey("cortar_espera_al_andar")
    val REDONDEO = stringPreferencesKey("redondeo")
}

/** Lee la tarifa guardada. Lo que falte o esté fuera de rango toma el valor por defecto. */
internal fun Preferences.aTarifa(): Tarifa {
    val d = Tarifa()
    return Tarifa(
        bandera = this[ClavesTarifa.BANDERA]?.takeIf { it >= 0 } ?: d.bandera,
        precioCuadra = this[ClavesTarifa.PRECIO_CUADRA]?.takeIf { it >= 0 } ?: d.precioCuadra,
        metrosPorCuadra = this[ClavesTarifa.METROS_POR_CUADRA]?.takeIf { it > 0 } ?: d.metrosPorCuadra,
        minutosGratis = this[ClavesTarifa.MINUTOS_GRATIS]?.takeIf { it >= 0 } ?: d.minutosGratis,
        minutosPorBloque = this[ClavesTarifa.MINUTOS_POR_BLOQUE]?.takeIf { it > 0 } ?: d.minutosPorBloque,
        precioBloque = this[ClavesTarifa.PRECIO_BLOQUE]?.takeIf { it >= 0 } ?: d.precioBloque,
        modoEspera = this[ClavesTarifa.MODO_ESPERA]
            ?.let { nombre -> ModoEspera.entries.firstOrNull { it.name == nombre } } ?: d.modoEspera,
        segundosParado = this[ClavesTarifa.SEGUNDOS_PARADO]?.takeIf { it > 0 } ?: d.segundosParado,
        cortarEsperaAlAndar = this[ClavesTarifa.CORTAR_ESPERA_AL_ANDAR] ?: d.cortarEsperaAlAndar,
        redondeo = this[ClavesTarifa.REDONDEO]
            ?.let { nombre -> Redondeo.entries.firstOrNull { it.name == nombre } } ?: d.redondeo,
    )
}

internal fun MutablePreferences.escribir(t: Tarifa) {
    this[ClavesTarifa.BANDERA] = t.bandera
    this[ClavesTarifa.PRECIO_CUADRA] = t.precioCuadra
    this[ClavesTarifa.METROS_POR_CUADRA] = t.metrosPorCuadra
    this[ClavesTarifa.MINUTOS_GRATIS] = t.minutosGratis
    this[ClavesTarifa.MINUTOS_POR_BLOQUE] = t.minutosPorBloque
    this[ClavesTarifa.PRECIO_BLOQUE] = t.precioBloque
    this[ClavesTarifa.MODO_ESPERA] = t.modoEspera.name
    this[ClavesTarifa.SEGUNDOS_PARADO] = t.segundosParado
    this[ClavesTarifa.CORTAR_ESPERA_AL_ANDAR] = t.cortarEsperaAlAndar
    this[ClavesTarifa.REDONDEO] = t.redondeo.name
}
