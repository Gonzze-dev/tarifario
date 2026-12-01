package com.remis.taximetro.gps

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.remis.taximetro.MainActivity
import com.remis.taximetro.R
import com.remis.taximetro.ui.minutosSegundos
import com.remis.taximetro.ui.pesos

/** Notificación fija mientras el viaje está en curso, con el total. */
object Notificacion {
    const val ID = 1
    private const val CANAL = "viaje"

    fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(CANAL, "Viaje en curso", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Muestra el total mientras el taxímetro está midiendo"
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    /** Texto de la notificación; se compara para no actualizarla si no cambió. */
    fun textos(ui: UiViaje): Pair<String, String> {
        val e = ui.estado ?: return "Taxímetro" to "Preparando el viaje…"
        val titulo = "Total ${pesos(e.desglose.total)}"
        val detalle = buildList {
            add(if (e.desglose.cuadras == 1L) "1 cuadra" else "${e.desglose.cuadras} cuadras")
            if (e.segundosEspera > 0 || e.esperando) add("espera ${minutosSegundos(e.segundosEspera)}")
            if (e.esperando) add("ESPERANDO")
            if (ui.gpsApagado) add("ubicación apagada") else if (e.sinSenal) add("sin señal GPS")
        }.joinToString(" · ")
        return titulo to detalle
    }

    fun construir(context: Context, ui: UiViaje): android.app.Notification {
        val (titulo, detalle) = textos(ui)
        val abrir = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CANAL)
            .setSmallIcon(R.drawable.ic_tab_taximetro)
            .setContentTitle(titulo)
            .setContentText(detalle)
            .setContentIntent(abrir)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}
