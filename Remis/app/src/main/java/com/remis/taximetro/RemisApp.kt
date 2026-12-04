package com.remis.taximetro

import android.app.Application
import android.content.pm.ApplicationInfo
import com.remis.taximetro.datos.AjustesRepo
import com.remis.taximetro.datos.HistorialRepo
import com.remis.taximetro.datos.LugaresRepo
import com.remis.taximetro.datos.TarifaRepo
import com.remis.taximetro.datos.ViajeRepo
import com.remis.taximetro.gps.ControlViaje
import com.remis.taximetro.red.ControlActualizacion
import com.remis.taximetro.red.ControlPresupuesto
import com.remis.taximetro.red.Geo

/** Objetos compartidos por toda la app: las pantallas y el servicio del taxímetro. */
class RemisApp : Application() {
    val tarifaRepo: TarifaRepo by lazy { TarifaRepo(this) }
    val ajustesRepo: AjustesRepo by lazy { AjustesRepo(this) }
    val viajeRepo: ViajeRepo by lazy { ViajeRepo(this) }
    val historialRepo: HistorialRepo by lazy { HistorialRepo(this) }
    val lugaresRepo: LugaresRepo by lazy { LugaresRepo(this) }
    val controlViaje: ControlViaje by lazy { ControlViaje(this, tarifaRepo, viajeRepo, historialRepo) }

    private val version: String by lazy {
        runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "0"
    }

    /** Los servidores de OpenStreetMap piden que cada app se identifique. */
    val controlPresupuesto: ControlPresupuesto by lazy {
        ControlPresupuesto(Geo(userAgent = "RemisTaximetro/$version (app familiar; Android)"), lugaresRepo)
    }

    /** Versiones nuevas desde GitHub. La de prueba (depurable) es otra app y no se actualiza así. */
    val controlActualizacion: ControlActualizacion by lazy {
        ControlActualizacion(
            app = this,
            versionInstalada = version,
            activa = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0,
            viajeEnCurso = { controlViaje.ui.value.enCurso },
        )
    }
}
