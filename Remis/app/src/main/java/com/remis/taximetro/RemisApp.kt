package com.remis.taximetro

import android.app.Application
import com.remis.taximetro.datos.TarifaRepo

/** Objetos compartidos por toda la app (pantallas y, más adelante, el servicio del taxímetro). */
class RemisApp : Application() {
    val tarifaRepo: TarifaRepo by lazy { TarifaRepo(this) }
}
