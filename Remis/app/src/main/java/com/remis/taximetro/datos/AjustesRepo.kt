package com.remis.taximetro.datos

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Claro u oscuro: igual que el celular, o fijo. */
enum class ModoTema { SISTEMA, CLARO, OSCURO }

private val Context.almacenAjustes by preferencesDataStore(name = "ajustes", corruptionHandler = archivoDanado())

/** Preferencias de la app que no son parte de la tarifa. */
class AjustesRepo(context: Context) {
    private val almacen = context.applicationContext.almacenAjustes

    val tema: Flow<ModoTema> = almacen.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.aModoTema() }

    suspend fun guardarTema(modo: ModoTema) {
        almacen.edit { it[CLAVE_TEMA] = modo.name }
    }
}

internal val CLAVE_TEMA = stringPreferencesKey("tema")

/** Sin nada guardado, o con un valor desconocido, sigue al celular. */
internal fun Preferences.aModoTema(): ModoTema =
    this[CLAVE_TEMA]?.let { nombre -> ModoTema.entries.firstOrNull { it.name == nombre } } ?: ModoTema.SISTEMA
