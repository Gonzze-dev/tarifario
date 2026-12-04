package com.remis.taximetro.datos

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.remis.taximetro.calculo.Desglose
import com.remis.taximetro.calculo.ModoEspera
import com.remis.taximetro.calculo.Redondeo
import com.remis.taximetro.calculo.Tarifa
import com.remis.taximetro.calculo.ViajeHistorial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Viajes terminados, en una base SQLite del teléfono (entra en la copia de seguridad de Google).
 * SQLite directo en lugar de Room: es una sola tabla y así no hace falta un procesador de anotaciones.
 */
class HistorialRepo(context: Context) {
    private val base = Base(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _viajes = MutableStateFlow<List<ViajeHistorial>?>(null)
    /** El más nuevo primero. Null mientras carga. */
    val viajes: StateFlow<List<ViajeHistorial>?> = _viajes.asStateFlow()

    init {
        scope.launch { recargar() }
    }

    suspend fun insertar(v: ViajeHistorial): Long = withContext(Dispatchers.IO) {
        val id = base.writableDatabase.insertOrThrow(TABLA, null, v.aValores())
        recargar()
        id
    }

    suspend fun borrar(id: Long) = withContext(Dispatchers.IO) {
        base.writableDatabase.delete(TABLA, "id = ?", arrayOf(id.toString()))
        recargar()
    }

    suspend fun borrarTodos() = withContext(Dispatchers.IO) {
        base.writableDatabase.delete(TABLA, null, null)
        recargar()
    }

    private fun recargar() {
        val lista = base.readableDatabase.query(TABLA, null, null, null, null, null, "inicio_ms DESC").use { c ->
            buildList { while (c.moveToNext()) add(c.aViaje()) }
        }
        _viajes.value = lista
    }

    private class Base(context: Context) : SQLiteOpenHelper(context, "historial.db", null, VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE $TABLA (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    inicio_ms INTEGER NOT NULL,
                    fin_ms INTEGER NOT NULL,
                    metros INTEGER NOT NULL,
                    segundos_espera INTEGER NOT NULL,
                    bandera INTEGER NOT NULL,
                    cuadras INTEGER NOT NULL,
                    importe_cuadras INTEGER NOT NULL,
                    bloques_espera INTEGER NOT NULL,
                    importe_espera INTEGER NOT NULL,
                    subtotal INTEGER NOT NULL,
                    total INTEGER NOT NULL,
                    t_bandera INTEGER NOT NULL,
                    t_precio_cuadra INTEGER NOT NULL,
                    t_metros_por_cuadra INTEGER NOT NULL,
                    t_minutos_gratis INTEGER NOT NULL,
                    t_minutos_por_bloque INTEGER NOT NULL,
                    t_precio_bloque INTEGER NOT NULL,
                    t_modo_espera TEXT NOT NULL,
                    t_segundos_parado INTEGER NOT NULL,
                    t_redondeo TEXT NOT NULL,
                    simulado INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX viajes_inicio ON $TABLA (inicio_ms)")
        }

        /**
         * Los viajes guardados en los celulares no se pueden perder: cada cambio de la tabla sube [VERSION],
         * cambia [onCreate] para las instalaciones nuevas y agrega acá el paso que lleva una base de la versión
         * anterior a la nueva (por ejemplo `1 -> db.execSQL("ALTER TABLE $TABLA ADD COLUMN ...")`).
         * Si falta un paso, la app falla al abrir la base en la versión de prueba, antes de llegar a los celulares,
         * en lugar de dejar de guardar viajes sin avisar.
         */
        override fun onUpgrade(db: SQLiteDatabase, anterior: Int, nueva: Int) {
            for (version in anterior until nueva) {
                when (version) {
                    else -> error("Falta la migración del historial de la versión $version a la ${version + 1}")
                }
            }
        }
    }

    private companion object {
        const val TABLA = "viajes"
        /** Versión de la tabla; ver [Base.onUpgrade]. */
        const val VERSION = 1

        fun ViajeHistorial.aValores() = ContentValues().apply {
            put("inicio_ms", inicioMs)
            put("fin_ms", finMs)
            put("metros", metros)
            put("segundos_espera", segundosEspera)
            put("bandera", desglose.bandera)
            put("cuadras", desglose.cuadras)
            put("importe_cuadras", desglose.importeCuadras)
            put("bloques_espera", desglose.bloquesEspera)
            put("importe_espera", desglose.importeEspera)
            put("subtotal", desglose.subtotal)
            put("total", desglose.total)
            put("t_bandera", tarifa.bandera)
            put("t_precio_cuadra", tarifa.precioCuadra)
            put("t_metros_por_cuadra", tarifa.metrosPorCuadra)
            put("t_minutos_gratis", tarifa.minutosGratis)
            put("t_minutos_por_bloque", tarifa.minutosPorBloque)
            put("t_precio_bloque", tarifa.precioBloque)
            put("t_modo_espera", tarifa.modoEspera.name)
            put("t_segundos_parado", tarifa.segundosParado)
            put("t_redondeo", tarifa.redondeo.name)
            put("simulado", if (simulado) 1 else 0)
        }

        fun Cursor.aViaje(): ViajeHistorial {
            fun l(col: String) = getLong(getColumnIndexOrThrow(col))
            fun i(col: String) = getInt(getColumnIndexOrThrow(col))
            fun s(col: String) = getString(getColumnIndexOrThrow(col))
            val d = Tarifa()
            return ViajeHistorial(
                id = l("id"),
                inicioMs = l("inicio_ms"),
                finMs = l("fin_ms"),
                metros = l("metros"),
                segundosEspera = l("segundos_espera"),
                desglose = Desglose(
                    bandera = l("bandera"),
                    cuadras = l("cuadras"),
                    importeCuadras = l("importe_cuadras"),
                    segundosEspera = l("segundos_espera"),
                    bloquesEspera = l("bloques_espera"),
                    importeEspera = l("importe_espera"),
                    subtotal = l("subtotal"),
                    total = l("total"),
                ),
                tarifa = Tarifa(
                    bandera = l("t_bandera"),
                    precioCuadra = l("t_precio_cuadra"),
                    metrosPorCuadra = i("t_metros_por_cuadra").coerceAtLeast(1),
                    minutosGratis = i("t_minutos_gratis").coerceAtLeast(0),
                    minutosPorBloque = i("t_minutos_por_bloque").coerceAtLeast(1),
                    precioBloque = l("t_precio_bloque"),
                    modoEspera = ModoEspera.entries.firstOrNull { it.name == s("t_modo_espera") } ?: d.modoEspera,
                    segundosParado = i("t_segundos_parado").coerceAtLeast(1),
                    redondeo = Redondeo.entries.firstOrNull { it.name == s("t_redondeo") } ?: d.redondeo,
                ),
                simulado = i("simulado") == 1,
            )
        }
    }
}
