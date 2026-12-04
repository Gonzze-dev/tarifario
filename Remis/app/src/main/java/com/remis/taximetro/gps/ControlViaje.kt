package com.remis.taximetro.gps

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.remis.taximetro.calculo.EstadoViaje
import com.remis.taximetro.calculo.Fase
import com.remis.taximetro.calculo.Punto
import com.remis.taximetro.calculo.Tarifa
import com.remis.taximetro.calculo.Taximetro
import com.remis.taximetro.calculo.ViajeHistorial
import com.remis.taximetro.datos.HistorialRepo
import com.remis.taximetro.datos.TarifaRepo
import com.remis.taximetro.datos.ViajeGuardado
import com.remis.taximetro.datos.ViajeRepo
import com.remis.taximetro.prueba.Prueba
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Lo que necesita la pantalla del taxímetro. */
data class UiViaje(
    /** Null si no hay viaje. */
    val estado: EstadoViaje? = null,
    val tarifa: Tarifa? = null,
    /** Hasta cuándo se puede reanudar un viaje recién terminado. */
    val reanudarHastaMs: Long? = null,
    /** Viaje sin terminar que quedó guardado (la app se cerró en pleno viaje). */
    val pendiente: ViajeGuardado? = null,
    /** La ubicación del teléfono está apagada. */
    val gpsApagado: Boolean = false,
    /** El servicio no pudo arrancar el GPS (por ejemplo, se quitó el permiso). */
    val errorGps: Boolean = false,
) {
    val enCurso: Boolean get() = estado?.fase == Fase.EN_CURSO
    val terminado: Boolean get() = estado?.fase == Fase.TERMINADO
}

/**
 * Lleva el viaje actual: lo arranca, recibe las lecturas del servicio, lo guarda cada 5 s y lo termina.
 * Todo corre en el hilo principal, así pantalla, GPS y reloj no se pisan.
 */
class ControlViaje(
    private val app: Context,
    private val tarifaRepo: TarifaRepo,
    private val viajeRepo: ViajeRepo,
    private val historialRepo: HistorialRepo,
    private val reloj: () -> Long = System::currentTimeMillis,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var taxi: Taximetro? = null
    /** Id en el historial del viaje recién terminado (para sacarlo si se reanuda). */
    private var guardadoEnHistorial: Deferred<Long?>? = null
    private var reanudarHastaMs: Long? = null
    private var finReanudar: Job? = null
    private var ultimoGuardadoMs = 0L
    private var gpsApagado = false
    private var errorGps = false

    private val _ui = MutableStateFlow(UiViaje())
    val ui: StateFlow<UiViaje> = _ui.asStateFlow()

    init {
        // Si la app se cerró en pleno viaje, se ofrece continuarlo.
        scope.launch {
            val guardado = viajeRepo.leer()
            if (taxi == null && guardado != null && guardado.instantanea.fase == Fase.EN_CURSO) {
                _ui.update { it.copy(pendiente = guardado) }
            }
        }
    }

    fun iniciar() {
        if (taxi != null) return
        scope.launch {
            if (taxi != null) return@launch
            val tarifa = tarifaRepo.tarifa.first()
            val nuevo = Taximetro(tarifa, reloj())
            taxi = nuevo
            errorGps = false
            Prueba.viajeIniciado(app, nuevo.inicioMs)
            _ui.update { it.copy(pendiente = null) }
            arrancarServicio()
            publicar()
            guardar()
        }
    }

    fun continuarPendiente() {
        val guardado = _ui.value.pendiente ?: return
        if (taxi != null) return
        taxi = Taximetro.restaurar(guardado.instantanea)
        errorGps = false
        Prueba.viajeIniciado(app, guardado.instantanea.inicioMs)
        _ui.update { it.copy(pendiente = null) }
        arrancarServicio()
        publicar()
        guardar()
    }

    /**
     * El sistema cerró la app en pleno viaje y volvió a arrancar el servicio: el viaje guardado sigue solo,
     * sin esperar a que alguien abra la app. Lo andado mientras tanto se suma en línea recta con la próxima lectura.
     * Devuelve si hay un viaje en curso para medir.
     */
    suspend fun seguirTrasReinicio(): Boolean {
        taxi?.let { return it.fase == Fase.EN_CURSO }
        val guardado = viajeRepo.leer()
        taxi?.let { return it.fase == Fase.EN_CURSO }
        if (guardado == null || guardado.instantanea.fase != Fase.EN_CURSO) return false
        taxi = Taximetro.restaurar(guardado.instantanea)
        errorGps = false
        Log.i("Remis", "Viaje retomado solo tras un cierre de la app")
        Prueba.viajeIniciado(app, guardado.instantanea.inicioMs)
        _ui.update { it.copy(pendiente = null) }
        publicar()
        guardar()
        return true
    }

    /** El viaje que quedó cortado se da por terminado donde se guardó por última vez, y va al historial. */
    fun terminarPendiente() {
        val guardado = _ui.value.pendiente ?: return
        if (taxi != null) return
        val t = Taximetro.restaurar(guardado.instantanea)
        t.terminar(guardado.guardadoMs)
        taxi = t
        reanudarHastaMs = null
        guardarEnHistorial(t, guardado.guardadoMs)
        _ui.update { it.copy(pendiente = null) }
        scope.launch { viajeRepo.borrar() }
        publicar()
    }

    fun descartarPendiente() {
        _ui.update { it.copy(pendiente = null) }
        scope.launch { viajeRepo.borrar() }
    }

    fun alternarEspera() {
        taxi?.alternarEspera(reloj()) ?: return
        publicar()
        guardar()
    }

    fun terminar() {
        val t = taxi ?: return
        if (t.fase != Fase.EN_CURSO) return
        val ahora = reloj()
        t.terminar(ahora)
        guardarEnHistorial(t, ahora)
        detenerServicio()
        Prueba.viajeTerminado()
        scope.launch { viajeRepo.borrar() }
        reanudarHastaMs = ahora + SEGUNDOS_PARA_REANUDAR * 1000L
        finReanudar?.cancel()
        finReanudar = scope.launch {
            delay(SEGUNDOS_PARA_REANUDAR * 1000L)
            reanudarHastaMs = null
            publicar()
        }
        publicar()
    }

    /** Cierra el viaje en curso sin pasarlo al historial (por ejemplo, se inició sin querer). */
    fun salirSinGuardar() {
        val t = taxi ?: return
        if (t.fase != Fase.EN_CURSO) return
        Log.i("Remis", "Viaje cerrado sin guardar")
        taxi = null
        guardadoEnHistorial = null
        reanudarHastaMs = null
        finReanudar?.cancel()
        detenerServicio()
        Prueba.viajeTerminado()
        scope.launch { viajeRepo.borrar() }
        publicar()
    }

    fun reanudar() {
        val t = taxi ?: return
        val hasta = reanudarHastaMs ?: return
        if (t.fase != Fase.TERMINADO || reloj() > hasta) return
        t.reanudar()
        // El viaje sigue: sale del historial hasta que se vuelva a terminar.
        val enHistorial = guardadoEnHistorial
        guardadoEnHistorial = null
        scope.launch { enHistorial?.await()?.let { historialRepo.borrar(it) } }
        Prueba.viajeIniciado(app, t.inicioMs)
        reanudarHastaMs = null
        finReanudar?.cancel()
        arrancarServicio()
        publicar()
        guardar()
    }

    /** Cierra el viaje terminado (ya está en el historial) y deja todo listo para el próximo. */
    fun nuevoViaje() {
        if (taxi?.fase == Fase.EN_CURSO) return
        taxi = null
        guardadoEnHistorial = null
        reanudarHastaMs = null
        finReanudar?.cancel()
        publicar()
    }

    // --- Desde el servicio ---

    fun nuevaLectura(p: Punto) {
        val t = taxi ?: return
        val lectura = t.nuevoPunto(p)
        Prueba.lectura(p, lectura, t.metrosRecorridos)
        errorGps = false
        publicar()
    }

    fun falloGps() {
        errorGps = true
        publicar()
    }

    /** Cada segundo: avanza el reloj del viaje y lo guarda cada 5 s. */
    fun tic() {
        val t = taxi ?: return
        val ahora = reloj()
        t.tic(ahora)
        publicar()
        if (ahora - ultimoGuardadoMs >= 5_000) guardar()
    }

    fun ubicacionDisponible(disponible: Boolean) {
        gpsApagado = !disponible
        publicar()
    }

    private fun publicar() {
        val t = taxi
        _ui.update {
            it.copy(
                estado = t?.estado(reloj()),
                tarifa = t?.tarifa,
                reanudarHastaMs = reanudarHastaMs,
                gpsApagado = gpsApagado && t?.fase == Fase.EN_CURSO,
                errorGps = errorGps && t?.fase == Fase.EN_CURSO,
            )
        }
    }

    private fun guardarEnHistorial(t: Taximetro, finMs: Long) {
        val viaje = ViajeHistorial.desde(
            estado = t.estado(finMs),
            tarifa = t.tarifa,
            inicioMs = t.inicioMs,
            finMs = finMs,
            simulado = Prueba.simulando != null,
        )
        guardadoEnHistorial = scope.async {
            runCatching { historialRepo.insertar(viaje) }
                .onFailure { Log.e("Remis", "No se pudo guardar el viaje en el historial", it) }
                .getOrNull()
        }
    }

    private fun guardar() {
        val t = taxi ?: return
        if (t.fase != Fase.EN_CURSO) return
        val ahora = reloj()
        ultimoGuardadoMs = ahora
        val instantanea = t.aInstantanea()
        scope.launch { viajeRepo.guardar(instantanea, ahora) }
    }

    private fun arrancarServicio() {
        ContextCompat.startForegroundService(app, Intent(app, TaximetroService::class.java))
    }

    private fun detenerServicio() {
        app.stopService(Intent(app, TaximetroService::class.java))
    }

    companion object {
        const val SEGUNDOS_PARA_REANUDAR = 30
    }
}
