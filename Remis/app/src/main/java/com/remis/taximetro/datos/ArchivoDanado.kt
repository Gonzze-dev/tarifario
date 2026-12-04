package com.remis.taximetro.datos

import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences

/**
 * Si un archivo guardado se daña (corte de luz justo al escribir, memoria llena), se empieza de cero en lugar de
 * que la app se cierre cada vez que lo lee o lo escribe. Cada lectura ya pone valores por defecto a lo que falte.
 */
internal fun archivoDanado() = ReplaceFileCorruptionHandler<Preferences> { e ->
    Log.e("Remis", "Archivo guardado dañado: se empieza de cero", e)
    emptyPreferences()
}
