package com.remis.taximetro.calculo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaximetroTest {

    private val manual = TARIFA_DE_PRUEBA.copy(modoEspera = ModoEspera.MANUAL)
    private val automatica = TARIFA_DE_PRUEBA.copy(modoEspera = ModoEspera.AUTOMATICA, segundosParado = 30)

    private fun viaje(r: Recorrido, tarifa: Tarifa = manual) = Taximetro(tarifa, T0).also { it.alimentar(r) }

    // --- Distancia ---

    @Test fun `350 m en linea recta son 3 cuadras`() {
        val r = Recorrido().inicio().manejar(350.0)
        val e = viaje(r).estado(r.t)
        assertEquals(350.0, e.metros, 10.0)
        assertEquals(3, e.desglose.cuadras)
    }

    @Test fun `10 min parado con el GPS temblando 15 m no suma nada`() {
        // El GPS dice "10 m de error" pero tiembla hasta 15 m (pasa: la precisión informada no es un máximo).
        // Las posiciones se separan más que el umbral; lo que frena es la velocidad que informa el GPS.
        val r = Recorrido(semilla = 7)
            .inicio(precision = 10f, ruidoM = 15.0)
            .parar(600, ruidoM = 15.0, precision = 10f)
        val e = viaje(r).estado(r.t)
        assertEquals(0.0, e.metros, 0.0)
        assertEquals(0, e.desglose.cuadras)
    }

    @Test fun `10 min parado temblando y sin velocidad del GPS tampoco suma`() {
        // Sin velocidad, el umbral es la suma de los dos radios de error (15 + 15 = 30 m).
        val r = Recorrido(semilla = 8)
            .inicio(precision = 15f, conVelocidad = false, ruidoM = 15.0)
            .parar(600, ruidoM = 15.0, precision = 15f, conVelocidad = false)
        assertEquals(0.0, viaje(r).estado(r.t).metros, 0.0)
    }

    @Test fun `andando despacio no se pierden metros`() {
        // A 4 km/h el GPS dice "parado", pero el ancla queda quieta y el tramo se suma al acelerar.
        val r = Recorrido().inicio().manejar(40.0, kmh = 4.0).manejar(100.0)
        assertEquals(140.0, viaje(r).estado(r.t).metros, 10.0)
    }

    @Test fun `un salto de 500 m en 1 s se descarta`() {
        val r = Recorrido().inicio().manejar(100.0)
        val taxi = viaje(r)
        val antes = r.puntos.size
        r.salto(500.0).manejar(100.0)
        val lecturaSalto = taxi.nuevoPunto(r.puntos[antes])
        assertEquals(TipoLectura.SALTO, lecturaSalto.tipo)
        taxi.alimentar(r, desdeIndice = antes + 1)
        assertEquals(200.0, taxi.estado(r.t).metros, 10.0)
    }

    @Test fun `si el primer punto estaba mal se reubica sin sumar`() {
        // Primera lectura corrida 400 m; las siguientes son las buenas.
        val r = Recorrido().salto(400.0, precision = 20f).parar(3)
        val taxi = Taximetro(manual, T0)
        val tipos = r.puntos.map { taxi.nuevoPunto(it).tipo }
        assertEquals(
            listOf(TipoLectura.PRIMER_PUNTO, TipoLectura.SALTO, TipoLectura.SALTO, TipoLectura.REUBICADO),
            tipos,
        )
        assertEquals(0.0, taxi.estado(r.t).metros, 0.0)
        r.manejar(200.0)
        taxi.alimentar(r, desdeIndice = 4)
        assertEquals(200.0, taxi.estado(r.t).metros, 10.0)
    }

    @Test fun `senal perdida 40 s y vuelve 300 m mas adelante suma los 300 m`() {
        val r = Recorrido().inicio().manejar(100.0)
        val taxi = viaje(r)
        val corte = r.t
        r.sinSenal(40, avanzaM = 300.0).manejar(100.0)
        assertTrue(taxi.estado(corte + 15_000).sinSenal)
        taxi.alimentar(r, desdeIndice = r.puntos.indexOfFirst { it.tiempoMs > corte })
        val e = taxi.estado(r.t)
        assertFalse(e.sinSenal)
        assertEquals(500.0, e.metros, 10.0)
    }

    @Test fun `senal perdida y vuelve con el auto ya parado suma lo andado en el corte`() {
        // Ej.: entra a un garaje andando, pierde la señal, estaciona; al volver la señal el GPS dice 0 km/h.
        val r = Recorrido().inicio().manejar(100.0)
        val taxi = viaje(r)
        val n = r.puntos.size
        r.sinSenal(30, avanzaM = 200.0).parar(5)
        taxi.alimentar(r, desdeIndice = n)
        assertEquals(300.0, taxi.estado(r.t).metros, 10.0)
    }

    @Test fun `lecturas con precision de 50 m se ignoran`() {
        val r = Recorrido().lecturasMalas(30, precision = 50f)
        val taxi = Taximetro(manual, T0)
        r.puntos.forEach { assertEquals(TipoLectura.MALA_PRECISION, taxi.nuevoPunto(it).tipo) }
        val e = taxi.estado(r.t)
        assertEquals(0.0, e.metros, 0.0)
        assertTrue(e.sinSenal)
        assertNull(e.velocidadKmh)
    }

    @Test fun `lecturas desordenadas se ignoran`() {
        val r = Recorrido().inicio().manejar(50.0)
        val taxi = viaje(r)
        val vieja = r.puntos[2]
        assertEquals(TipoLectura.FUERA_DE_ORDEN, taxi.nuevoPunto(vieja).tipo)
    }

    // --- Velocidad ---

    @Test fun `sin velocidad del GPS se calcula con distancia y tiempo`() {
        val r = Recorrido().inicio(conVelocidad = false).manejar(300.0, kmh = 36.0, conVelocidad = false)
        val taxi = Taximetro(automatica.copy(segundosParado = 5), T0)
        taxi.alimentar(r)
        val andando = taxi.estado(r.t)
        assertEquals(36.0, andando.velocidadKmh!!, 6.0)
        assertEquals(300.0, andando.metros, 10.0)
        assertFalse(andando.esperando)

        // Parado sin velocidad: después de unos segundos sin moverse, cuenta como parado y arranca la espera.
        val n = r.puntos.size
        r.parar(12, conVelocidad = false)
        taxi.alimentar(r, desdeIndice = n)
        val parado = taxi.estado(r.t)
        assertEquals(0.0, parado.velocidadKmh!!, 0.0)
        assertTrue(parado.esperando)
    }

    // --- Espera automática ---

    @Test fun `espera automatica arranca a los N s parado y se corta al moverse`() {
        val r = Recorrido().inicio().manejar(100.0)
        val paradaDesde = r.t + 1000 // primera lectura parado
        r.parar(50).manejar(100.0)
        val taxi = Taximetro(automatica, T0)

        var i = taxi.alimentar(r, hastaMs = paradaDesde + 29_000)
        assertFalse(taxi.estado(paradaDesde + 29_000).esperando)
        i = taxi.alimentar(r, desdeIndice = i, hastaMs = paradaDesde + 30_000)
        assertTrue(taxi.estado(paradaDesde + 30_000).esperando)

        taxi.alimentar(r, desdeIndice = i)
        val fin = taxi.estado(r.t)
        assertFalse(fin.esperando)
        assertEquals(20, fin.segundosEspera) // 50 s parado − 30 s para que arranque
        assertEquals(200.0, fin.metros, 10.0)
    }

    @Test fun `senal perdida estando en espera automatica la espera sigue contando`() {
        val r = Recorrido().inicio().parar(40) // espera desde T0 + 30 s
        val taxi = viaje(r, automatica)
        r.sinSenal(60)
        val medio = taxi.estado(T0 + 70_000)
        assertTrue(medio.sinSenal)
        assertTrue(medio.esperando)
        assertEquals(40, medio.segundosEspera)

        val n = r.puntos.size
        r.parar(5)
        taxi.alimentar(r, desdeIndice = n)
        val fin = taxi.estado(r.t)
        assertFalse(fin.sinSenal)
        assertTrue(fin.esperando)
        assertEquals(75, fin.segundosEspera) // de T0+30 s a T0+105 s
    }

    @Test fun `senal perdida en movimiento la espera no arranca`() {
        val r = Recorrido().inicio().manejar(200.0) // termina en T0 + 20 s andando
        val taxi = viaje(r, automatica)
        val corte = r.t
        r.sinSenal(60)
        for (s in 1..60) {
            taxi.tic(corte + s * 1000L)
            assertFalse("segundo $s del corte", taxi.estado(corte + s * 1000L).esperando)
        }
        // Vuelve la señal con el auto quieto: la cuenta de parado empieza recién ahí.
        val vuelve = r.t + 1000
        val n = r.puntos.size
        r.parar(40)
        var i = taxi.alimentar(r, desdeIndice = n, hastaMs = vuelve + 29_000)
        assertFalse(taxi.estado(vuelve + 29_000).esperando)
        taxi.alimentar(r, desdeIndice = i, hastaMs = vuelve + 30_000)
        assertTrue(taxi.estado(vuelve + 30_000).esperando)
    }

    @Test fun `parado un rato corto y se corta la senal al volver la cuenta de parado empieza de nuevo`() {
        val r = Recorrido().inicio().parar(15) // 15 s parado, todavía sin espera
        val taxi = viaje(r, automatica)
        r.sinSenal(60) // al volver ya no se sabe si estuvo parado todo ese tiempo
        val vuelve = r.t + 1000
        val n = r.puntos.size
        r.parar(40)
        var i = taxi.alimentar(r, desdeIndice = n, hastaMs = vuelve + 29_000)
        val antes = taxi.estado(vuelve + 29_000)
        assertFalse(antes.esperando)
        assertEquals(0, antes.segundosEspera)
        taxi.alimentar(r, desdeIndice = i, hastaMs = vuelve + 30_000)
        assertTrue(taxi.estado(vuelve + 30_000).esperando)
    }

    @Test fun `parado casi N s y se corta la senal la espera arranca a tiempo`() {
        // 25 s parado y se corta: a los 30 s todavía no se declaró "sin señal" (eso es a los 10 s del corte).
        val r = Recorrido().inicio().parar(25)
        val taxi = viaje(r, automatica)
        val e = taxi.estado(T0 + 60_000) // sin tic en el medio
        assertTrue(e.esperando)
        assertEquals(30, e.segundosEspera) // desde T0+30 s
    }

    // --- Espera manual ---

    @Test fun `con espera manual quedarse parado no activa la espera`() {
        val r = Recorrido().inicio().parar(120)
        assertFalse(viaje(r, manual).estado(r.t).esperando)
    }

    @Test fun `espera manual se corta sola al volver a andar`() {
        val r = Recorrido().inicio().manejar(100.0)
        val taxi = viaje(r)
        val n = r.puntos.size
        val desde = r.t
        assertTrue(taxi.alternarEspera(desde))
        r.parar(60).manejar(100.0)
        taxi.alimentar(r, desdeIndice = n)
        val e = taxi.estado(r.t)
        assertFalse(e.esperando)
        // A 36 km/h el primer tramo que suma llega a los 2 s de arrancar (20 m, más que el umbral de 15 m).
        assertEquals(62, e.segundosEspera)
        assertEquals(200.0, e.metros, 10.0)
    }

    @Test fun `con la opcion apagada la espera manual sigue hasta tocar SEGUIR`() {
        val r = Recorrido().inicio().manejar(100.0)
        val taxi = viaje(r, manual.copy(cortarEsperaAlAndar = false))
        val n = r.puntos.size
        val desde = r.t
        taxi.alternarEspera(desde)
        r.parar(60).manejar(100.0)
        taxi.alimentar(r, desdeIndice = n)
        val e = taxi.estado(r.t)
        assertTrue(e.esperando)
        assertEquals((r.t - desde) / 1000, e.segundosEspera)
    }

    @Test fun `apretar ESPERA terminando de frenar no la corta`() {
        val r = Recorrido().inicio().manejar(100.0)
        val taxi = viaje(r)
        val n = r.puntos.size
        val desde = r.t
        taxi.alternarEspera(desde)
        // Rueda 20 m a 10 km/h (8 s) y se queda quieto: un tramo suma, pero cae dentro de la gracia de 10 s.
        r.manejar(20.0, kmh = 10.0).parar(60)
        taxi.alimentar(r, desdeIndice = n)
        val e = taxi.estado(r.t)
        assertTrue(e.esperando)
        assertTrue("sumó lo que rodó", e.metros > 105.0)
        assertEquals((r.t - desde) / 1000, e.segundosEspera)
    }

    @Test fun `espera manual con el auto quieto no se corta si la senal vuelve corrida`() {
        // Sin señal un minuto y vuelve 40 m más allá con el GPS diciendo "parado": se suman los metros
        // (pudo haberse movido en el corte), pero no hay nada que diga que siguió el viaje.
        val r = Recorrido().inicio().manejar(100.0)
        val taxi = viaje(r)
        val n = r.puntos.size
        taxi.alternarEspera(r.t)
        r.parar(20).sinSenal(60, avanzaM = 40.0).parar(5)
        taxi.alimentar(r, desdeIndice = n)
        val e = taxi.estado(r.t)
        assertTrue(e.esperando)
        assertEquals(140.0, e.metros, 5.0)
    }

    @Test fun `con espera automatica el boton manual no hace nada`() {
        val taxi = Taximetro(automatica, T0)
        assertFalse(taxi.alternarEspera(T0 + 1000))
        assertFalse(taxi.estado(T0 + 2000).esperando)
    }

    @Test fun `ejemplo del plan 1250 m y 8 20 de espera manual dan 2600`() {
        val r = Recorrido().inicio().manejar(1250.0)
        val taxi = viaje(r)
        val n = r.puntos.size
        assertTrue(taxi.alternarEspera(r.t))
        val desde = r.t
        r.parar(500)
        taxi.alimentar(r, desdeIndice = n)
        assertFalse(taxi.alternarEspera(desde + 500_000))
        taxi.terminar(desde + 500_000)
        val e = taxi.estado(desde + 600_000)
        assertEquals(Fase.TERMINADO, e.fase)
        assertEquals(12, e.desglose.cuadras)
        assertEquals(500, e.segundosEspera)
        assertEquals(4, e.desglose.bloquesEspera)
        assertEquals(2600, e.desglose.total)
    }

    // --- Terminar, reanudar y continuar ---

    @Test fun `terminado no suma ni cuenta tiempo y al reanudar suma lo andado en el medio`() {
        val r = Recorrido().inicio().manejar(200.0)
        val taxi = viaje(r)
        val fin = r.t
        taxi.terminar(fin)
        val n = r.puntos.size
        r.manejar(100.0)
        taxi.alimentar(r, desdeIndice = n)
        val terminado = taxi.estado(r.t)
        assertEquals(200.0, terminado.metros, 10.0)
        assertEquals((fin - T0) / 1000, terminado.segundosTotales)

        taxi.reanudar()
        val m = r.puntos.size
        r.manejar(50.0)
        taxi.alimentar(r, desdeIndice = m)
        assertEquals(350.0, taxi.estado(r.t).metros, 10.0)
    }

    @Test fun `un viaje guardado a mitad y recuperado termina igual que sin cortar`() {
        val r = Recorrido(semilla = 3).inicio().manejar(500.0).parar(40, ruidoM = 8.0).manejar(300.0)
        val corte = T0 + 85_000 // parado desde T0+51 s: espera automática desde T0+81 s

        val entero = Taximetro(automatica, T0).also { it.alimentar(r) }

        val primero = Taximetro(automatica, T0)
        val i = primero.alimentar(r, hastaMs = corte)
        val guardado = primero.aInstantanea()
        val recuperado = Taximetro.restaurar(guardado)
        recuperado.alimentar(r, desdeIndice = i)

        assertEquals(entero.estado(r.t), recuperado.estado(r.t))
        assertEquals(entero.aInstantanea(), recuperado.aInstantanea())
    }

    @Test fun `viaje recien iniciado sin senal todavia`() {
        val taxi = Taximetro(manual, T0)
        val e = taxi.estado(T0 + 3000)
        assertFalse(e.sinSenal) // los primeros segundos se espera al GPS
        assertNull(e.velocidadKmh)
        assertEquals(1000, e.desglose.total)
        assertTrue(taxi.estado(T0 + 15_000).sinSenal)
    }
}
