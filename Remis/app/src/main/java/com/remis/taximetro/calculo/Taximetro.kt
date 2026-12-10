package com.remis.taximetro.calculo

import kotlin.math.max

/** Valores del filtro GPS. Son los iniciales del plan; se ajustan con la prueba real en el auto. */
data class ParametrosGps(
    /** Lecturas con un radio de error mayor se descartan. */
    val precisionMaximaM: Double = 30.0,
    /** Distancia mínima al último punto aceptado para sumar un tramo. */
    val distanciaMinimaM: Double = 10.0,
    /**
     * El tramo también tiene que superar la precisión informada por este factor. Con tramos cortos, el temblor
     * del GPS hace zigzag y suma de más; con tramos largos se pierde un poco en las esquinas.
     * Con el simulador (ruido de 4 a 12 m, recta y con esquinas): ×1 sumaba hasta +55 %; ×3 queda en ±2 %.
     */
    val factorPrecision: Double = 3.0,
    /** Más rápido que esto es un salto imposible del GPS. */
    val velocidadMaximaKmh: Double = 150.0,
    /** Por debajo de esto el auto está parado. */
    val velocidadParadoKmh: Double = 5.0,
    /** Sin lecturas buenas durante este tiempo, se considera que no hay señal. */
    val segundosSinSenal: Int = 10,
    /** Saltos seguidos y coherentes entre sí que indican que el equivocado era el punto anterior. */
    val saltosParaReubicar: Int = 3,
    /** Cuando el GPS no informa velocidad, cuánto dura la última calculada si no hubo movimiento. */
    val segundosVelocidadVigente: Int = 3,
    /**
     * El freno por velocidad ("el GPS dice que está parado, no sumes") solo vale con señal continua.
     * Si hubo un hueco más largo que esto, el auto pudo moverse en el medio y se suma lo andado.
     */
    val segundosSenalContinua: Int = 3,
    /**
     * Espera manual que se corta sola: los primeros segundos después de apretar ESPERA no la cortan,
     * porque el auto puede estar terminando de frenar.
     */
    val segundosGraciaEspera: Int = 10,
)

enum class Fase { EN_CURSO, TERMINADO }

/** Qué pasó con cada lectura; se usa para el registro GPS de la versión de prueba. */
enum class TipoLectura {
    /** La primera lectura buena: desde acá se mide. */
    PRIMER_PUNTO,
    /** Se sumó un tramo. */
    SUMO,
    /** El auto está parado o se movió menos que el temblor del GPS: no suma. */
    QUIETO,
    /** Radio de error demasiado grande: se ignora. */
    MALA_PRECISION,
    /** Salto imposible (más de la velocidad máxima): se ignora. */
    SALTO,
    /** Varios saltos coherentes: el punto anterior estaba mal y se mide desde acá, sin sumar. */
    REUBICADO,
    /** Llegó con una hora anterior a la última lectura: se ignora. */
    FUERA_DE_ORDEN,
    /** El viaje está terminado. */
    IGNORADO,
}

data class Lectura(val tipo: TipoLectura, val metrosSumados: Double = 0.0)

/** Lo que muestra la pantalla en un momento dado. */
data class EstadoViaje(
    val fase: Fase,
    val metros: Double,
    val segundosEspera: Long,
    val esperando: Boolean,
    val sinSenal: Boolean,
    val segundosTotales: Long,
    /** Null si todavía no hay señal o se perdió. */
    val velocidadKmh: Double?,
    val precisionM: Float?,
    val desglose: Desglose,
)

/** Todo el estado del viaje, para guardarlo y continuarlo si la app se cierra. */
data class Instantanea(
    val tarifa: Tarifa,
    val inicioMs: Long,
    val fase: Fase,
    val terminadoMs: Long?,
    val metros: Double,
    val ancla: Punto?,
    val previo: Punto?,
    val ultimoTiempoMs: Long?,
    val ultimaSenalMs: Long,
    val velocidadMs: Double?,
    val ultimoMovimientoMs: Long?,
    val esperaAcumMs: Long,
    val esperandoDesdeMs: Long?,
    val paradoDesdeMs: Long?,
)

/**
 * El taxímetro: recibe lecturas de ubicación y el paso del tiempo, y lleva metros y espera.
 * No sabe de dónde vienen los puntos (GPS real, simulador o test) ni usa el reloj del teléfono:
 * toda la hora llega desde afuera, así se prueba igual que en el auto.
 *
 * Cómo cuenta metros:
 * - Mide desde un "ancla" (el último punto aceptado). Un tramo se suma cuando el auto se alejó del ancla
 *   al menos 10 m o el radio de error, lo que sea mayor. Así el temblor del GPS estando parado no suma
 *   y lo que se avanza despacio se suma después, en línea recta.
 * - Si el GPS informa que va a menos de 5 km/h, no se suma aunque la posición se haya corrido.
 * - Si el GPS no informa velocidad, el tramo tiene que superar la suma de los radios de error del ancla
 *   y del punto nuevo (dos lecturas del mismo lugar no pueden estar más lejos que eso).
 *
 * Espera automática: arranca después de [Tarifa.segundosParado] parado (esos segundos no se cobran)
 * y se corta al moverse. Sin señal mantiene el estado que tenía: si estaba contando sigue, si no, no arranca.
 *
 * Espera manual: la arranca y la corta el botón. Con [Tarifa.cortarEsperaAlAndar] también se corta sola
 * cuando se suma un tramo andando (no un corrimiento del GPS con el auto quieto), pasados
 * [ParametrosGps.segundosGraciaEspera] desde que se apretó ESPERA.
 */
class Taximetro(
    val tarifa: Tarifa,
    val inicioMs: Long,
    private val params: ParametrosGps = ParametrosGps(),
) {
    private val velocidadMaximaMs = params.velocidadMaximaKmh / 3.6
    private val velocidadParadoMs = params.velocidadParadoKmh / 3.6
    private val sinSenalMs = params.segundosSinSenal * 1000L

    var fase = Fase.EN_CURSO
        private set
    private var terminadoMs: Long? = null
    private var metros = 0.0
    private var ancla: Punto? = null
    /** Última lectura buena que no fue un salto. */
    private var previo: Punto? = null
    /** Hora de la última lectura buena (incluidos saltos), para descartar las que llegan desordenadas. */
    private var ultimoTiempoMs: Long? = null
    /** Hora de la última lectura con buena precisión; al arrancar, la del inicio. */
    private var ultimaSenalMs = inicioMs
    private var velocidadMs: Double? = null
    private var ultimoMovimientoMs: Long? = null
    private var esperaAcumMs = 0L
    private var esperandoDesdeMs: Long? = null
    private var paradoDesdeMs: Long? = null
    private val saltos = ArrayDeque<Punto>()

    val metrosRecorridos: Double get() = metros

    fun nuevoPunto(pt: Punto): Lectura {
        if (fase == Fase.TERMINADO) return Lectura(TipoLectura.IGNORADO)
        ultimoTiempoMs?.let { if (pt.tiempoMs <= it) return Lectura(TipoLectura.FUERA_DE_ORDEN) }

        avanzar(pt.tiempoMs)
        val precision = pt.precisionM?.toDouble()
        if (precision != null && precision > params.precisionMaximaM) return Lectura(TipoLectura.MALA_PRECISION)

        val anterior = previo
        ultimoTiempoMs = pt.tiempoMs
        ultimaSenalMs = pt.tiempoMs

        val (lectura, velocidad) = medir(pt, precision, anterior)
        if (lectura.tipo != TipoLectura.SALTO) previo = pt
        velocidadMs = velocidad
        val parado = velocidad < velocidadParadoMs
        actualizarEspera(pt.tiempoMs, parado)
        if (lectura.tipo == TipoLectura.SUMO && !parado) cortarEsperaManual(pt.tiempoMs)
        return lectura
    }

    /** Paso del tiempo sin lecturas nuevas (el servicio lo llama cada segundo). */
    fun tic(ahoraMs: Long) {
        if (fase == Fase.EN_CURSO) avanzar(ahoraMs)
    }

    /** Botón ESPERA / SEGUIR. Solo funciona con espera manual. Devuelve si quedó esperando. */
    fun alternarEspera(ahoraMs: Long): Boolean {
        if (fase != Fase.EN_CURSO || tarifa.modoEspera != ModoEspera.MANUAL) return esperandoDesdeMs != null
        if (esperandoDesdeMs != null) cerrarEspera(ahoraMs) else esperandoDesdeMs = ahoraMs
        return esperandoDesdeMs != null
    }

    fun terminar(ahoraMs: Long) {
        if (fase != Fase.EN_CURSO) return
        avanzar(ahoraMs)
        if (esperandoDesdeMs != null) cerrarEspera(ahoraMs)
        paradoDesdeMs = null
        fase = Fase.TERMINADO
        terminadoMs = ahoraMs
    }

    /**
     * Vuelve a poner en marcha un viaje terminado sin querer. El ancla se conserva, así que lo que el auto
     * se haya movido mientras estuvo terminado se suma en línea recta con la próxima lectura.
     */
    fun reanudar() {
        if (fase != Fase.TERMINADO) return
        fase = Fase.EN_CURSO
        terminadoMs = null
        paradoDesdeMs = null
    }

    /** Estado para mostrar. También avanza el reloj hasta [ahoraMs]. */
    fun estado(ahoraMs: Long): EstadoViaje {
        if (fase == Fase.EN_CURSO) avanzar(ahoraMs)
        val fin = terminadoMs ?: ahoraMs
        val segundosEspera = segundosEspera(fin)
        val sinSenal = fase == Fase.EN_CURSO && sinSenal(ahoraMs)
        return EstadoViaje(
            fase = fase,
            metros = metros,
            segundosEspera = segundosEspera,
            esperando = esperandoDesdeMs != null,
            sinSenal = sinSenal,
            segundosTotales = ((fin - inicioMs) / 1000).coerceAtLeast(0),
            velocidadKmh = if (sinSenal || previo == null) null else (velocidadMs ?: 0.0) * 3.6,
            precisionM = if (sinSenal) null else previo?.precisionM,
            desglose = tarifa.calcular(metros, segundosEspera),
        )
    }

    fun aInstantanea() = Instantanea(
        tarifa = tarifa,
        inicioMs = inicioMs,
        fase = fase,
        terminadoMs = terminadoMs,
        metros = metros,
        ancla = ancla,
        previo = previo,
        ultimoTiempoMs = ultimoTiempoMs,
        ultimaSenalMs = ultimaSenalMs,
        velocidadMs = velocidadMs,
        ultimoMovimientoMs = ultimoMovimientoMs,
        esperaAcumMs = esperaAcumMs,
        esperandoDesdeMs = esperandoDesdeMs,
        paradoDesdeMs = paradoDesdeMs,
    )

    companion object {
        fun restaurar(i: Instantanea, params: ParametrosGps = ParametrosGps()) =
            Taximetro(i.tarifa, i.inicioMs, params).apply {
                fase = i.fase
                terminadoMs = i.terminadoMs
                metros = i.metros
                ancla = i.ancla
                previo = i.previo
                ultimoTiempoMs = i.ultimoTiempoMs
                ultimaSenalMs = i.ultimaSenalMs
                velocidadMs = i.velocidadMs
                ultimoMovimientoMs = i.ultimoMovimientoMs
                esperaAcumMs = i.esperaAcumMs
                esperandoDesdeMs = i.esperandoDesdeMs
                paradoDesdeMs = i.paradoDesdeMs
            }
    }

    // --- Medición ---

    /** Decide qué hacer con una lectura de buena precisión. Devuelve la lectura y la velocidad (m/s). */
    private fun medir(pt: Punto, precision: Double?, anterior: Punto?): Pair<Lectura, Double> {
        val informada = pt.velocidadMs?.toDouble()
        val a = ancla
        if (a == null) {
            ancla = pt
            return Lectura(TipoLectura.PRIMER_PUNTO) to (informada ?: 0.0)
        }

        val d = distanciaMetros(a, pt)
        val segundos = (pt.tiempoMs - a.tiempoMs) / 1000.0
        val umbral = if (informada != null) {
            max(params.distanciaMinimaM, params.factorPrecision * (precision ?: 0.0))
        } else {
            val suma = (precision ?: 0.0) + (a.precisionM?.toDouble() ?: 0.0)
            max(params.distanciaMinimaM, max(suma, params.factorPrecision * (precision ?: 0.0)))
        }

        if (d < umbral) {
            saltos.clear()
            return Lectura(TipoLectura.QUIETO) to (informada ?: velocidadSinMovimiento(pt.tiempoMs))
        }
        if (d / segundos > velocidadMaximaMs) return salto(pt)
        saltos.clear()
        val senalContinua = anterior != null &&
            pt.tiempoMs - anterior.tiempoMs <= params.segundosSenalContinua * 1000L
        if (informada != null && informada < velocidadParadoMs && senalContinua) {
            return Lectura(TipoLectura.QUIETO) to informada
        }

        metros += d
        ancla = pt
        ultimoMovimientoMs = pt.tiempoMs
        val calculada = if (anterior != null && pt.tiempoMs > anterior.tiempoMs) {
            distanciaMetros(anterior, pt) / ((pt.tiempoMs - anterior.tiempoMs) / 1000.0)
        } else {
            d / segundos
        }
        return Lectura(TipoLectura.SUMO, d) to (informada ?: calculada)
    }

    private fun salto(pt: Punto): Pair<Lectura, Double> {
        saltos.addLast(pt)
        while (saltos.size > params.saltosParaReubicar) saltos.removeFirst()
        val coherentes = saltos.size == params.saltosParaReubicar &&
            saltos.zipWithNext().all { (x, y) ->
                distanciaMetros(x, y) / ((y.tiempoMs - x.tiempoMs) / 1000.0) <= velocidadMaximaMs
            }
        if (coherentes) {
            ancla = pt
            saltos.clear()
            ultimoMovimientoMs = null
            return Lectura(TipoLectura.REUBICADO) to (pt.velocidadMs?.toDouble() ?: 0.0)
        }
        return Lectura(TipoLectura.SALTO) to (velocidadMs ?: 0.0)
    }

    /** Sin velocidad del GPS: la última calculada vale unos segundos; después, si no se movió, está parado. */
    private fun velocidadSinMovimiento(ahoraMs: Long): Double {
        val ultimo = ultimoMovimientoMs ?: return 0.0
        return if (ahoraMs - ultimo <= params.segundosVelocidadVigente * 1000L) velocidadMs ?: 0.0 else 0.0
    }

    // --- Espera ---

    private fun sinSenal(ahoraMs: Long) = ahoraMs - ultimaSenalMs >= sinSenalMs

    /** Procesa el paso del tiempo: arranque de la espera automática y pérdida de señal. */
    private fun avanzar(ahoraMs: Long) {
        val sinSenal = sinSenal(ahoraMs)
        if (tarifa.modoEspera == ModoEspera.AUTOMATICA) {
            // Si la señal se perdió, la espera pudo arrancar hasta el momento en que se declaró perdida.
            activarEsperaHasta(if (sinSenal) ultimaSenalMs + sinSenalMs else ahoraMs)
        }
        if (sinSenal && esperandoDesdeMs == null) paradoDesdeMs = null
    }

    private fun actualizarEspera(ahoraMs: Long, parado: Boolean) {
        if (tarifa.modoEspera != ModoEspera.AUTOMATICA) return
        if (parado) {
            if (paradoDesdeMs == null) paradoDesdeMs = ahoraMs
            activarEsperaHasta(ahoraMs)
        } else {
            paradoDesdeMs = null
            if (esperandoDesdeMs != null) cerrarEspera(ahoraMs)
        }
    }

    /** El auto volvió a andar con la espera manual contando. */
    private fun cortarEsperaManual(ahoraMs: Long) {
        if (tarifa.modoEspera != ModoEspera.MANUAL || !tarifa.cortarEsperaAlAndar) return
        val desde = esperandoDesdeMs ?: return
        if (ahoraMs - desde >= params.segundosGraciaEspera * 1000L) cerrarEspera(ahoraMs)
    }

    private fun activarEsperaHasta(limiteMs: Long) {
        val desde = paradoDesdeMs ?: return
        if (esperandoDesdeMs != null) return
        val arranque = desde + tarifa.segundosParado * 1000L
        if (arranque <= limiteMs) esperandoDesdeMs = arranque
    }

    private fun cerrarEspera(ahoraMs: Long) {
        val desde = esperandoDesdeMs ?: return
        esperaAcumMs += (ahoraMs - desde).coerceAtLeast(0)
        esperandoDesdeMs = null
    }

    private fun segundosEspera(hastaMs: Long): Long {
        val enCurso = esperandoDesdeMs?.let { (hastaMs - it).coerceAtLeast(0) } ?: 0
        return (esperaAcumMs + enCurso) / 1000
    }
}
