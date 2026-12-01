package com.remis.taximetro.red

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Extremo { DESDE, HASTA }

data class UiPresupuesto(
    val textoDesde: String = "",
    val textoHasta: String = "",
    val desde: Lugar? = null,
    val hasta: Lugar? = null,
    /** Resultados de la última búsqueda y para qué campo son. */
    val resultados: List<Lugar>? = null,
    val resultadosPara: Extremo? = null,
    /** Qué marca un toque en el mapa. */
    val marcaMapa: Extremo = Extremo.DESDE,
    val ruta: Ruta? = null,
    val minutosEspera: String = "",
    val cargando: Boolean = false,
    val error: String? = null,
) {
    fun texto(e: Extremo) = if (e == Extremo.DESDE) textoDesde else textoHasta
}

/** Estado de la pestaña Presupuesto. Vive mientras la app está abierta, así no se pierde al cambiar de pestaña. */
class ControlPresupuesto(private val geo: Geo) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _ui = MutableStateFlow(UiPresupuesto())
    val ui: StateFlow<UiPresupuesto> = _ui.asStateFlow()
    private var trabajoRuta: Job? = null

    fun cambiarTexto(e: Extremo, texto: String) = _ui.update {
        // Al escribir de nuevo, el lugar elegido deja de valer.
        if (e == Extremo.DESDE) it.copy(textoDesde = texto, desde = null, ruta = null)
        else it.copy(textoHasta = texto, hasta = null, ruta = null)
    }

    fun buscar(e: Extremo) {
        val texto = _ui.value.texto(e).trim()
        if (texto.isEmpty()) return
        _ui.update { it.copy(cargando = true, error = null, resultados = null, resultadosPara = null) }
        scope.launch {
            try {
                val lugares = geo.buscar(texto)
                when (lugares.size) {
                    0 -> _ui.update {
                        it.copy(error = "No encontré \"$texto\" en Gualeguaychú. Probá escribirlo de otra forma o tocá el mapa.")
                    }
                    1 -> elegir(e, lugares.first())
                    else -> _ui.update { it.copy(resultados = lugares, resultadosPara = e) }
                }
            } catch (ex: Exception) {
                _ui.update { it.copy(error = mensaje(ex)) }
            } finally {
                _ui.update { it.copy(cargando = false) }
            }
        }
    }

    fun elegirResultado(lugar: Lugar) {
        val e = _ui.value.resultadosPara ?: return
        elegir(e, lugar)
    }

    fun cerrarResultados() = _ui.update { it.copy(resultados = null, resultadosPara = null) }

    fun marcarCon(e: Extremo) = _ui.update { it.copy(marcaMapa = e) }

    /** Toque en el mapa: pone el punto y busca la dirección más cercana. */
    fun tocarMapa(lat: Double, lon: Double) {
        val e = _ui.value.marcaMapa
        elegir(e, Lugar(lat, lon, "Buscando dirección…"))
        scope.launch {
            val nombre = try {
                geo.direccion(lat, lon) ?: "Punto en el mapa"
            } catch (ex: Exception) {
                "Punto en el mapa"
            }
            _ui.update {
                // Solo si el punto sigue siendo el mismo (no lo cambiaron mientras tanto).
                val actual = if (e == Extremo.DESDE) it.desde else it.hasta
                if (actual == null || actual.lat != lat || actual.lon != lon) return@update it
                val lugar = actual.copy(nombre = nombre)
                if (e == Extremo.DESDE) it.copy(desde = lugar, textoDesde = nombre) else it.copy(hasta = lugar, textoHasta = nombre)
            }
        }
    }

    fun invertir() {
        _ui.update { it.copy(desde = it.hasta, hasta = it.desde, textoDesde = it.textoHasta, textoHasta = it.textoDesde, ruta = null) }
        calcularRuta()
    }

    fun cambiarEspera(texto: String) = _ui.update { it.copy(minutosEspera = texto.filter(Char::isDigit).take(3)) }

    fun limpiar() {
        trabajoRuta?.cancel()
        _ui.value = UiPresupuesto()
    }

    private fun elegir(e: Extremo, lugar: Lugar) {
        _ui.update {
            val base = it.copy(resultados = null, resultadosPara = null, error = null, ruta = null)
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
        _ui.update { it.copy(cargando = true, error = null) }
        trabajoRuta = scope.launch {
            try {
                val ruta = geo.ruta(desde, hasta)
                // Se compara por coordenadas: el nombre puede llegar después (dirección del punto tocado).
                _ui.update { if (mismoPunto(it.desde, desde) && mismoPunto(it.hasta, hasta)) it.copy(ruta = ruta) else it }
            } catch (ex: Exception) {
                _ui.update { it.copy(error = mensaje(ex)) }
            } finally {
                _ui.update { it.copy(cargando = false) }
            }
        }
    }

    private fun mismoPunto(a: Lugar?, b: Lugar) = a != null && a.lat == b.lat && a.lon == b.lon

    private fun mensaje(ex: Exception) = when (ex) {
        is ErrorGeo -> ex.message ?: "Error de mapas"
        is kotlinx.coroutines.CancellationException -> throw ex
        else -> "No se pudo consultar el mapa: ${ex.message}"
    }
}
