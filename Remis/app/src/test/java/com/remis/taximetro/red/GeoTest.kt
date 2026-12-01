package com.remis.taximetro.red

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GeoTest {

    // Respuestas con la forma real de Nominatim y OSRM (datos inventados).
    private val busqueda = """
        [
          {"lat": "-33.0101", "lon": "-58.5160", "name": "", "display_name": "650, San Martín, Gualeguaychú, Entre Ríos, Argentina",
           "address": {"house_number": "650", "road": "San Martín", "city": "Gualeguaychú"}},
          {"lat": "-33.0094", "lon": "-58.5172", "name": "Plaza San Martín", "display_name": "Plaza San Martín, Gualeguaychú",
           "address": {"road": "Urquiza", "city": "Gualeguaychú"}},
          {"lat": "-34.6037", "lon": "-58.3816", "name": "San Martín", "display_name": "San Martín, Buenos Aires",
           "address": {"road": "San Martín"}},
          {"lat": "-33.0110", "lon": "-58.5150", "name": "", "display_name": "San Martín, Gualeguaychú",
           "address": {"road": "San Martín"}}
        ]
    """.trimIndent()

    @Test fun `busqueda arma nombres cortos y descarta lo que queda fuera de Gualeguaychu`() {
        val lugares = Geo.parsearBusqueda(busqueda)
        assertEquals(listOf("San Martín 650", "Plaza San Martín (Urquiza)", "San Martín"), lugares.map { it.nombre })
        assertEquals(-33.0101, lugares[0].lat, 1e-9)
        assertEquals(-58.5160, lugares[0].lon, 1e-9)
    }

    @Test fun `busqueda sin resultados`() = assertEquals(emptyList<Lugar>(), Geo.parsearBusqueda("[]"))

    @Test fun `direccion del punto tocado en el mapa`() {
        val json = """{"lat": "-33.01", "lon": "-58.51", "name": "", "display_name": "1200, Urquiza, Gualeguaychú",
            "address": {"house_number": "1200", "road": "Urquiza"}}"""
        assertEquals("Urquiza 1200", Geo.parsearDireccion(json))
        assertNull(Geo.parsearDireccion("""{"error": "Unable to geocode"}"""))
    }

    @Test fun `ruta por calles de OSRM`() {
        val json = """{"code": "Ok", "routes": [{"distance": 2340.5, "duration": 372.1,
            "geometry": {"type": "LineString", "coordinates": [[-58.5172, -33.0094], [-58.5160, -33.0101], [-58.5100, -33.0150]]}}]}"""
        val r = Geo.parsearRuta(json)
        assertEquals(2340.5, r.metros, 0.0)
        assertEquals(372.1, r.segundos, 0.0)
        assertEquals(3, r.puntos.size)
        assertEquals(-33.0094 to -58.5172, r.puntos.first()) // (lat, lon), al revés que OSRM
    }

    @Test fun `sin ruta posible da un error para mostrar`() {
        try {
            Geo.parsearRuta("""{"code": "NoRoute", "message": "Impossible route"}""")
            fail("Tendría que haber fallado")
        } catch (e: ErrorGeo) {
            assertTrue(e.message!!.contains("No se encontró una ruta"))
        }
    }

    @Test fun `nominatim recibe como mucho una consulta por segundo y repetidas salen de la cache`() = runBlocking {
        var ahora = 0L
        val esperas = mutableListOf<Long>()
        val urls = mutableListOf<String>()
        val geo = Geo(
            userAgent = "prueba",
            descargar = { url, ua ->
                assertEquals("prueba", ua)
                urls += url
                ahora += 200 // cada consulta tarda 200 ms
                if (url.contains("/reverse")) "{}" else "[]"
            },
            reloj = { ahora },
            esperar = { esperas += it; ahora += it },
        )
        geo.buscar("San Martín 650")
        geo.buscar("Urquiza 1200")
        geo.buscar("san martín 650") // repetida (sin importar mayúsculas): no consulta
        geo.direccion(-33.01, -58.51)
        assertEquals(3, urls.size)
        assertEquals(listOf(1100L, 1100L), esperas)
        assertTrue(urls[0].contains("bounded=1") && urls[0].contains("countrycodes=ar"))
        assertTrue(urls[0].contains("q=San+Mart%C3%ADn+650"))
    }

    @Test fun `la cache olvida lo mas viejo`() {
        val c = Cache<String, Int>(2)
        c["a"] = 1
        c["b"] = 2
        c["c"] = 3
        assertNull(c["a"])
        assertEquals(3, c["c"])
    }
}
