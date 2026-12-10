package com.remis.taximetro.calculo

import kotlin.math.floor

/** Cómo se activa la espera durante un viaje. */
enum class ModoEspera { MANUAL, AUTOMATICA }

/** Redondeo del total al múltiplo más cercano; la mitad redondea para arriba. */
enum class Redondeo(val multiplo: Long) {
    EXACTO(1),
    A_10(10),
    A_50(50),
    A_100(100);

    fun aplicar(pesos: Long): Long =
        if (multiplo <= 1) pesos else ((pesos + multiplo / 2) / multiplo) * multiplo
}

/**
 * La tarifa configurada. Importes en pesos enteros.
 * Los valores por defecto son los de prueba del plan; cada uno pone los suyos en Configuración.
 */
data class Tarifa(
    // Valores con los que arranca la app hasta que se guarde otra tarifa en Configuración (3/12/2026;
    // metros por cuadra pasó de 75 a 96 el 10/12/2026).
    val bandera: Long = 800,
    val precioCuadra: Long = 200,
    val metrosPorCuadra: Int = 96,
    val minutosGratis: Int = 6,
    val minutosPorBloque: Int = 1,
    val precioBloque: Long = 180,
    val modoEspera: ModoEspera = ModoEspera.MANUAL,
    val segundosParado: Int = 30,
    /** Con espera manual: la espera se corta sola cuando el auto vuelve a andar, sin tocar SEGUIR. */
    val cortarEsperaAlAndar: Boolean = true,
    val redondeo: Redondeo = Redondeo.EXACTO,
) {
    init {
        require(bandera >= 0 && precioCuadra >= 0 && precioBloque >= 0) { "Los importes no pueden ser negativos" }
        require(metrosPorCuadra > 0) { "Metros por cuadra tiene que ser mayor a 0" }
        require(minutosGratis >= 0) { "Minutos gratis no puede ser negativo" }
        require(minutosPorBloque > 0) { "El bloque de espera tiene que ser de al menos 1 minuto" }
        require(segundosParado > 0) { "Segundos parado tiene que ser mayor a 0" }
    }

    /** Cuadras completas: 350 m son 3 cuadras; la cuarta se suma al llegar a 400 m. */
    fun cuadras(metros: Double): Long =
        if (metros <= 0.0) 0 else floor(metros / metrosPorCuadra).toLong()

    /** Bloques de espera a cobrar, después de los minutos gratis. Un bloque empezado se cobra entero. */
    fun bloquesEspera(segundosEspera: Long): Long {
        val cobrables = segundosEspera - minutosGratis * 60L
        if (cobrables <= 0) return 0
        val bloque = minutosPorBloque * 60L
        return (cobrables + bloque - 1) / bloque
    }

    fun calcular(metros: Double, segundosEspera: Long): Desglose {
        val cuadras = cuadras(metros)
        val bloques = bloquesEspera(segundosEspera)
        val importeCuadras = cuadras * precioCuadra
        val importeEspera = bloques * precioBloque
        val subtotal = bandera + importeCuadras + importeEspera
        return Desglose(
            bandera = bandera,
            cuadras = cuadras,
            importeCuadras = importeCuadras,
            segundosEspera = segundosEspera,
            bloquesEspera = bloques,
            importeEspera = importeEspera,
            subtotal = subtotal,
            total = redondeo.aplicar(subtotal),
        )
    }
}

/** Detalle de un cálculo, para mostrar en pantalla y guardar en el historial. */
data class Desglose(
    val bandera: Long,
    val cuadras: Long,
    val importeCuadras: Long,
    val segundosEspera: Long,
    val bloquesEspera: Long,
    val importeEspera: Long,
    /** Total antes del redondeo. */
    val subtotal: Long,
    val total: Long,
)
