package com.remis.taximetro.red

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface EstadoActualizacion {
    /** Al día, todavía buscando o sin internet: no se muestra nada. */
    data object AlDia : EstadoActualizacion

    /** Hay una versión nueva para instalar. [aviso]: qué pasó la última vez que se intentó. */
    data class Disponible(val version: VersionPublicada, val aviso: String? = null) : EstadoActualizacion

    /** [porcentaje] es null si el servidor no dice el tamaño. */
    data class Descargando(val version: VersionPublicada, val porcentaje: Int?) : EstadoActualizacion
}

/**
 * Busca en GitHub si hay una versión nueva y, si se toca Actualizar, la baja y abre el instalador de Android,
 * que pregunta antes de instalar. Solo en la versión normal: la de prueba es otra app y no se actualiza así.
 * Nunca abre el instalador con un viaje en curso (al instalar, Android cierra la app).
 */
class ControlActualizacion(
    private val app: Context,
    private val versionInstalada: String,
    private val activa: Boolean,
    private val viajeEnCurso: () -> Boolean,
    private val reloj: () -> Long = System::currentTimeMillis,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val userAgent = "RemisTaximetro/$versionInstalada (app familiar; Android)"
    private val carpeta get() = File(app.cacheDir, "actualizacion")
    private var ultimaBusquedaMs: Long? = null
    private var busqueda: Job? = null

    private val _estado = MutableStateFlow<EstadoActualizacion>(EstadoActualizacion.AlDia)
    val estado: StateFlow<EstadoActualizacion> = _estado.asStateFlow()

    /** Se llama cada vez que se abre la app; busca como mucho cada [HORAS_ENTRE_BUSQUEDAS] horas. */
    fun buscar() {
        if (!activa || busqueda?.isActive == true || _estado.value != EstadoActualizacion.AlDia) return
        val ahora = reloj()
        ultimaBusquedaMs?.let { if (ahora - it < HORAS_ENTRE_BUSQUEDAS * 3_600_000L) return }
        ultimaBusquedaMs = ahora
        busqueda = scope.launch {
            val publicada = runCatching { leerUltimaVersion(bajarTexto(URL_ULTIMA_VERSION)) }
                .onFailure { Log.i("Remis", "No se pudo buscar una versión nueva: ${it.message}") }
                .getOrNull()
            if (publicada != null && esMasNueva(publicada.version, versionInstalada)) {
                _estado.value = EstadoActualizacion.Disponible(publicada)
            } else {
                // Al día: se borra el APK que haya quedado de una actualización anterior.
                withContext(Dispatchers.IO) { carpeta.deleteRecursively() }
            }
        }
    }

    /** Android pide una sola vez permiso para que la app instale su versión nueva (desde Android 8). */
    fun puedeInstalar(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || app.packageManager.canRequestPackageInstalls()

    /** Baja el APK (si no estaba bajado) y abre el instalador de Android. */
    fun bajarEInstalar() {
        val version = (_estado.value as? EstadoActualizacion.Disponible)?.version ?: return
        _estado.value = EstadoActualizacion.Descargando(version, null)
        scope.launch {
            val archivo = runCatching { bajarApk(version) }
                .onFailure { Log.w("Remis", "No se pudo bajar la versión ${version.version}", it) }
                .getOrNull()
            _estado.value = when {
                archivo == null -> EstadoActualizacion.Disponible(
                    version,
                    aviso = "No se pudo bajar la versión nueva. Revisá la conexión y probá de nuevo.",
                )
                viajeEnCurso() -> EstadoActualizacion.Disponible(
                    version,
                    aviso = "Ya se bajó. Para instalarla, tocá Actualizar cuando no haya un viaje en curso.",
                )
                // Si en el instalador se toca Cancelar, se puede volver a intentar.
                else -> runCatching { abrirInstalador(archivo) }.fold(
                    onSuccess = { EstadoActualizacion.Disponible(version) },
                    onFailure = { EstadoActualizacion.Disponible(version, aviso = "No se pudo abrir el instalador de Android.") },
                )
            }
        }
    }

    private suspend fun bajarTexto(url: String): String = withContext(Dispatchers.IO) {
        val con = conectar(url).apply { setRequestProperty("Accept", "application/vnd.github+json") }
        try {
            if (con.responseCode != 200) throw IOException("GitHub respondió ${con.responseCode}")
            con.inputStream.bufferedReader().use { it.readText() }
        } finally {
            con.disconnect()
        }
    }

    private suspend fun bajarApk(version: VersionPublicada): File = withContext(Dispatchers.IO) {
        val destino = File(carpeta, "Remis-${version.version}.apk")
        if (destino.exists()) return@withContext destino
        carpeta.deleteRecursively()
        carpeta.mkdirs()
        val parcial = File(carpeta, "${destino.name}.parcial")
        val con = conectar(version.urlApk)
        try {
            if (con.responseCode != 200) throw IOException("La descarga respondió ${con.responseCode}")
            val total = con.contentLengthLong
            var leidos = 0L
            var ultimoPorcentaje = -1
            con.inputStream.use { entrada ->
                parcial.outputStream().use { salida ->
                    val bufer = ByteArray(64 * 1024)
                    while (true) {
                        val n = entrada.read(bufer)
                        if (n < 0) break
                        salida.write(bufer, 0, n)
                        leidos += n
                        if (total > 0) {
                            val porcentaje = (leidos * 100 / total).toInt()
                            if (porcentaje != ultimoPorcentaje) {
                                ultimoPorcentaje = porcentaje
                                _estado.value = EstadoActualizacion.Descargando(version, porcentaje)
                            }
                        }
                    }
                }
            }
            if (total > 0 && leidos != total) throw IOException("Descarga cortada: $leidos de $total bytes")
            if (!parcial.renameTo(destino)) throw IOException("No se pudo guardar el APK")
            destino
        } finally {
            con.disconnect()
            parcial.delete()
        }
    }

    private fun conectar(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", userAgent)
    }

    private fun abrirInstalador(apk: File) {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.archivos", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
    }

    companion object {
        const val HORAS_ENTRE_BUSQUEDAS = 6
    }
}
