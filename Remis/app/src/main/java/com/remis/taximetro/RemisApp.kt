package com.remis.taximetro

import android.app.Application
import com.remis.taximetro.datos.HistorialRepo
import com.remis.taximetro.datos.TarifaRepo
import com.remis.taximetro.datos.ViajeRepo
import com.remis.taximetro.gps.ControlViaje

/** Objetos compartidos por toda la app: las pantallas y el servicio del taxímetro. */
class RemisApp : Application() {
    val tarifaRepo: TarifaRepo by lazy { TarifaRepo(this) }
    val viajeRepo: ViajeRepo by lazy { ViajeRepo(this) }
    val historialRepo: HistorialRepo by lazy { HistorialRepo(this) }
    val controlViaje: ControlViaje by lazy { ControlViaje(this, tarifaRepo, viajeRepo, historialRepo) }
}
