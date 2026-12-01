package com.remis.taximetro.prueba

import com.remis.taximetro.calculo.Lectura
import com.remis.taximetro.calculo.Punto
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Guarda cada lectura del viaje en un CSV, para revisar después de una vuelta real qué sumó y qué no.
 * Un archivo por viaje; si el viaje se continúa o se reanuda, se sigue escribiendo en el mismo.
 * Queda en Android/data/com.remis.taximetro.debug/files/registros/.
 */
class RegistroGps(private val carpeta: File) {
    private var escritor: BufferedWriter? = null
    private val formatoArchivo = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    private val formatoHora = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun abrir(inicioMs: Long) {
        cerrar()
        carpeta.mkdirs()
        val archivo = File(carpeta, "viaje-${formatoArchivo.format(Date(inicioMs))}.csv")
        val nuevo = !archivo.exists()
        // Modo agregar: si el viaje se continúa, no se pisa lo anterior.
        escritor = FileWriter(archivo, true).buffered().also {
            if (nuevo) {
                it.write("hora_ms,hora,lat,lon,precision_m,velocidad_kmh,tipo,metros_sumados,metros_total,fuente\n")
                it.flush()
            }
        }
    }

    fun escribir(p: Punto, l: Lectura, metrosTotal: Double, fuente: String) {
        val e = escritor ?: return
        val linea = listOf(
            p.tiempoMs.toString(),
            formatoHora.format(Date(p.tiempoMs)),
            "%.7f".format(Locale.US, p.lat),
            "%.7f".format(Locale.US, p.lon),
            p.precisionM?.let { "%.1f".format(Locale.US, it) } ?: "",
            p.velocidadMs?.let { "%.1f".format(Locale.US, it * 3.6) } ?: "",
            l.tipo.name,
            "%.1f".format(Locale.US, l.metrosSumados),
            "%.1f".format(Locale.US, metrosTotal),
            fuente,
        ).joinToString(",")
        e.write(linea)
        e.newLine()
        e.flush() // si la app se cierra de golpe, lo escrito queda
    }

    fun cerrar() {
        runCatching { escritor?.close() }
        escritor = null
    }
}
