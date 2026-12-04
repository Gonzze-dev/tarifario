package com.remis.taximetro.red

import com.remis.taximetro.datos.LugaresRepo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Extremo { DESDE, HASTA }

/** Pedido al mapa para que se acerque a una calle o a un punto. El [id] cambia en cada pedido. */
data class Enfoque(val id: Int, val caja: Caja?, val lat: Double, val lon: Double)

data class UiPresupuesto(
    val textoDesde: String = "",
    val textoHasta: String = "",
    val desde: Lugar? = null,
    val hasta: Lugar? = null,
    /** Sugerencias mientras se escribe, y para qué campo son. */
    val sugerencias: List<Lugar> = emptyList(),
    val sugerenciasPara: Extremo? = null,
    val buscando: Boolean = false,
    /** Se eligió una calle sin el número en el mapa: falta tocar la cuadra exacta. */
    val esperandoToque: Extremo? = null,
    /** Qué marca un toque en el mapa. */
    val marcaMapa: Extremo = Extremo.DESDE,
    val enfoque: Enfoque? = null,
    val guardados: List<Lugar> = emptyList(),
    val ruta: Ruta? = null,
    val minutosEspera: String = "",
    val calculandoRuta: Boolean = false,
    val error: String? = null,
) {
    fun texto(e: Extremo) = if (e == Extremo.DESDE) textoDesde else textoHasta
    fun lugar(e: Extremo) = if (e == Extremo.DESDE) desde else hasta
}

/** Estado de la pestaña Presupuesto. Vive mientras la app está abierta, así no se pierde al cambiar de pestaña. */
class ControlPresupuesto(private val geo: Geo, private val lugaresRepo: LugaresRepo) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _ui = MutableStateFlow(UiPresupuesto())
    val ui: StateFlow<UiPresupuesto> = _ui.asStateFlow()
    private var trabajoSugerencias: Job? = null
    private var trabajoRuta: Job? = null
    private var proximoEnfoque = 1

    init {
        scope.launch { lugaresRepo.lugares.collect { lista -> _ui.update { it.copy(guardados = lista) } } }
    }

    /** Al escribir: el lugar elegido deja de valer y, tras una pausa corta, aparecen sugerencias. */
    fun cambiarTexto(e: Extremo, texto: String) {
        _ui.update {
            val base = it.copy(ruta = null, esperandoToque = if (it.esperandoToque == e) null else it.esperandoToque)
            if (e == Extremo.DESDE) base.copy(textoDesde = texto, desde = null) else base.copy(textoHasta = texto, hasta = null)
        }
        trabajoSugerencias?.cancel()
        val q = texto.trim()
        if (q.isEmpty()) {
            _ui.update { it.copy(sugerencias = emptyList(), sugerenciasPara = null, buscando = false) }
            return
        }
        // Primero los lugares guardados, al instante.
        val propios = _ui.value.guardados.filter { Geo.coincide(q, it.nombre) }
        _ui.update { it.copy(sugerencias = propios, sugerenciasPara = e, buscando = q.length >= 3, error = null) }
        if (q.length < 3) return
        trabajoSugerencias = scope.launch {
            delay(450) // se espera a que deje de escribir
            try {
                val delMapa = geo.sugerencias(q).filter { l -> propios.none { it.nombre == l.nombre } }
                _ui.update { if (it.texto(e).trim() == q) it.copy(sugerencias = propios + delMapa) else it }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                _ui.update { it.copy(error = mensaje(ex)) }
            } finally {
                _ui.update { if (it.texto(e).trim() == q) it.copy(buscando = false) else it }
            }
        }
    }

    fun elegirSugerencia(e: Extremo, lugar: Lugar) {
        trabajoSugerencias?.cancel()
        if (lugar.tipo == TipoLugar.CALLE) {
            // Una calle es una línea: hay que tocar la cuadra en el mapa. El nombre queda como se escribió.
            val texto = if (lugar.numero != null) _ui.value.texto(e).trim() else lugar.nombre
            _ui.update {
                val base = it.copy(
                    sugerencias = emptyList(), sugerenciasPara = null, buscando = false,
                    esperandoToque = e, marcaMapa = e, ruta = null,
                    enfoque = Enfoque(proximoEnfoque++, lugar.caja, lugar.lat, lugar.lon),
                )
                if (e == Extremo.DESDE) base.copy(textoDesde = texto, desde = null) else base.copy(textoHasta = texto, hasta = null)
            }
            return
        }
        elegir(e, lugar, enfocar = true)
    }

    fun cerrarSugerencias() {
        trabajoSugerencias?.cancel()
        _ui.update { it.copy(sugerencias = emptyList(), sugerenciasPara = null, buscando = false) }
    }

    fun marcarCon(e: Extremo) = _ui.update { it.copy(marcaMapa = e) }

    /** Toque en el mapa: pone el punto. Si se estaba esperando la cuadra de una calle, queda con el nombre escrito. */
    fun tocarMapa(lat: Double, lon: Double) {
        val u = _ui.value
        val pendiente = u.esperandoToque
        if (pendiente != null) {
            val nombre = u.texto(pendiente).trim().ifEmpty { "Punto en el mapa" }
            elegir(pendiente, Lugar(lat, lon, nombre, TipoLugar.DIRECCION), enfocar = false)
            return
        }
        val e = u.marcaMapa
        elegir(e, Lugar(lat, lon, "Buscando dirección…"), enfocar = false)
        scope.launch {
            val nombre = try {
                geo.direccion(lat, lon) ?: "Punto en el mapa"
            } catch (ex: Exception) {
                "Punto en el mapa"
            }
            _ui.update {
                // Solo si el punto sigue siendo el mismo (no lo cambiaron mientras tanto).
                val actual = it.lugar(e)
                if (actual == null || actual.lat != lat || actual.lon != lon) return@update it
                val lugar = actual.copy(nombre = nombre)
                if (e == Extremo.DESDE) it.copy(desde = lugar, textoDesde = nombre) else it.copy(hasta = lugar, textoHasta = nombre)
            }
        }
    }

    fun guardarLugar(e: Extremo, nombre: String) {
        val l = _ui.value.lugar(e) ?: return
        val limpio = nombre.trim().ifEmpty { return }
        scope.launch {
            runCatching { lugaresRepo.guardar(limpio, l.lat, l.lon) }
                .onFailure { _ui.update { it.copy(error = "No se pudo guardar «$limpio» en Mis lugares.") } }
        }
        _ui.update {
            val guardado = l.copy(nombre = limpio, tipo = TipoLugar.GUARDADO)
            if (e == Extremo.DESDE) it.copy(desde = guardado, textoDesde = limpio) else it.copy(hasta = guardado, textoHasta = limpio)
        }
    }

    fun borrarGuardado(nombre: String) {
        scope.launch {
            runCatching { lugaresRepo.borrar(nombre) }
                .onFailure { _ui.update { it.copy(error = "No se pudo borrar «$nombre» de Mis lugares.") } }
        }
    }

    fun invertir() {
        _ui.update { it.copy(desde = it.hasta, hasta = it.desde, textoDesde = it.textoHasta, textoHasta = it.textoDesde, ruta = null) }
        calcularRuta()
    }

    fun cambiarEspera(texto: String) = _ui.update { it.copy(minutosEspera = texto.filter(Char::isDigit).take(3)) }

    fun limpiar() {
        trabajoRuta?.cancel()
        trabajoSugerencias?.cancel()
        // El mapa vuelve a mostrar la ciudad entera.
        val ciudad = Caja(oeste = -58.55, sur = -33.035, este = -58.48, norte = -32.985)
        _ui.update {
            UiPresupuesto(guardados = it.guardados, enfoque = Enfoque(proximoEnfoque++, ciudad, Zona.CENTRO_LAT, Zona.CENTRO_LON))
        }
    }

    private fun elegir(e: Extremo, lugar: Lugar, enfocar: Boolean) {
        _ui.update {
            val base = it.copy(
                sugerencias = emptyList(), sugerenciasPara = null, buscando = false, error = null, ruta = null,
                esperandoToque = if (it.esperandoToque == e) null else it.esperandoToque,
                enfoque = if (enfocar) Enfoque(proximoEnfoque++, null, lugar.lat, lugar.lon) else it.enfoque,
            )
            if (e == Extremo.DESDE) {
                // Con el origen puesto, el próximo toque en el mapa marca el destino.
                base.copy(desde = lugar, textoDesde = lugar.nombre, marcaMapa = if (it.hasta == null) Extremo.HASTA else it.marcaMapa)
            } else {
                base.copy(hasta = lugar, textoHasta = lugar.nombre)
            }
        }
        calcularRuta()
    }

    private fun calcularRuta() {
        val u = _ui.value
        val desde = u.desde ?: return
        val hasta = u.hasta ?: return
        trabajoRuta?.cancel()
        _ui.update { it.copy(calculandoRuta = true, error = null) }
        trabajoRuta = scope.launch {
            try {
                val ruta = geo.ruta(desde, hasta)
                // Se compara por coordenadas: el nombre puede llegar después (dirección del punto tocado).
                _ui.update { if (mismoPunto(it.desde, desde) && mismoPunto(it.hasta, hasta)) it.copy(ruta = ruta) else it }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                _ui.update { it.copy(error = mensaje(ex)) }
            } finally {
                _ui.update { it.copy(calculandoRuta = false) }
            }
        }
    }

    private fun mismoPunto(a: Lugar?, b: Lugar) = a != null && a.lat == b.lat && a.lon == b.lon

    private fun mensaje(ex: Exception) = when (ex) {
        is ErrorGeo -> ex.message ?: "Error de mapas"
        else -> "No se pudo consultar el mapa: ${ex.message}"
    }
}
