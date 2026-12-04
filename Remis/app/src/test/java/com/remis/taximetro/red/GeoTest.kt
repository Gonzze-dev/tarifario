package com.remis.taximetro.red

import com.remis.taximetro.datos.LugaresRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GeoTest {

    // Respuestas con la forma real de Photon (datos inventados, coordenadas dentro de Gualeguaychú).
    private fun feature(tipo: String, props: String, lat: Double = -33.01, lon: Double = -58.52) =
        """{"type":"Feature","geometry":{"type":"Point","coordinates":[$lon,$lat]},"properties":{"type":"$tipo",$props}}"""

    private fun photon(vararg features: String) = """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""

    private val calleMolinari = feature(
        "street", """"osm_key":"highway","name":"Molinari","city":"Gualeguaychú","extent":[-58.55,-33.02,-58.54,-33.03]""",
    )
    private val calleJuanB = feature("street", """"osm_key":"highway","name":"Juan B. Molinari"""")
    private val barrio = feature("locality", """"osm_key":"place","name":"Molinari"""")
    private val ciudad = feature("city", """"osm_key":"place","name":"Gualeguaychú"""")
    private val casa = feature("house", """"osm_key":"place","street":"San Martín","housenumber":"650"""")
    private val otraCasa = feature("house", """"osm_key":"place","street":"1 de Mayo","housenumber":"4"""")
    private val hospital = feature("house", """"osm_key":"amenity","name":"Hospital Centenario","street":"Urquiza","housenumber":"1848"""")
    private val lejos = feature("street", """"name":"Molinari"""", lat = -34.6, lon = -58.4)

    @Test fun `separa calle y numero`() {
        assertEquals("Molinari" to 1865, Geo.separarAltura("Molinari 1865"))
        assertEquals("25 de Mayo" to 500, Geo.separarAltura(" 25 de Mayo 500 "))
        assertEquals("25 de Mayo" to null, Geo.separarAltura("25 de Mayo"))
        assertEquals("Hospital" to null, Geo.separarAltura("Hospital"))
    }

    @Test fun `coincidencias sin acentos y por comienzo de palabra`() {
        assertTrue(Geo.coincide("moli", "Molinari 1865"))
        assertTrue(Geo.coincide("molinari 18", "Molinari 1865"))
        assertTrue(Geo.coincide("san martin", "San Martín 650"))
        assertTrue(Geo.coincide("CASA", "Casa"))
        assertFalse(Geo.coincide("urquiza", "Molinari 1865"))
        assertFalse(Geo.coincide("   ", "Casa"))
    }

    @Test fun `photon arma nombres cortos y descarta ciudades y lo que queda lejos`() {
        val l = Geo.parsearPhoton(photon(calleMolinari, barrio, ciudad, casa, hospital, lejos))
        assertEquals(
            listOf("Molinari", "Molinari (barrio)", "San Martín 650", "Hospital Centenario (Urquiza 1848)"),
            l.map { it.nombre },
        )
        assertEquals(TipoLugar.CALLE, l[0].tipo)
        assertEquals(Caja(-58.55, -33.03, -58.54, -33.02), l[0].caja)
        assertEquals(TipoLugar.DIRECCION, l[2].tipo)
        assertEquals(650, l[2].numero)
        assertEquals(TipoLugar.LUGAR, l[3].tipo)
    }

    @Test fun `calle con un numero que no esta en el mapa propone la calle para tocar la cuadra`() {
        val crudos = Geo.parsearPhoton(photon(calleMolinari, calleJuanB, barrio, otraCasa))
        val s = Geo.armarSugerencias(crudos, "Molinari", 1865)
        assertEquals(listOf("Molinari", "Juan B. Molinari", "Molinari (barrio)"), s.map { it.nombre })
        assertEquals("No está el 1865 en el mapa: elegila y tocá la cuadra", s[0].detalle)
        assertEquals(1865, s[0].numero)
        // La casa "1 de Mayo 4" no tiene nada que ver: se descarta.
        assertTrue(s.none { it.nombre == "1 de Mayo 4" })
    }

    @Test fun `si la direccion esta en el mapa va primero y sin aviso`() {
        val crudos = Geo.parsearPhoton(photon(feature("street", """"name":"San Martín""""), casa))
        val s = Geo.armarSugerencias(crudos, "san martin", 650)
        assertEquals("San Martín 650", s.first().nombre)
        assertNull(s.first().detalle)
        assertNull(s.first { it.tipo == TipoLugar.CALLE }.detalle)
    }

    @Test fun `sin numero las sugerencias quedan como vienen`() {
        val crudos = Geo.parsearPhoton(photon(hospital, barrio))
        assertEquals(crudos, Geo.armarSugerencias(crudos, "hosp", null))
    }

    @Test fun `con numero y sin la calle en la respuesta busca la calle sola`() = runBlocking {
        val urls = mutableListOf<String>()
        val geo = Geo(
            userAgent = "prueba",
            descargar = { url, _ ->
                urls += url
                if (url.contains("q=Molinari+1865")) photon(barrio) else photon(calleMolinari)
            },
            reloj = { 0L },
            esperar = {},
        )
        val s = geo.sugerencias("Molinari 1865")
        assertEquals(2, urls.size)
        assertTrue(urls[1].endsWith("q=Molinari"))
        assertEquals("Molinari", s.first().nombre)
        assertEquals(TipoLugar.CALLE, s.first().tipo)
    }

    @Test fun `las consultas se espacian y las repetidas salen de la cache`() = runBlocking {
        var ahora = 0L
        val esperas = mutableListOf<Long>()
        val urls = mutableListOf<String>()
        val geo = Geo(
            userAgent = "prueba",
            descargar = { url, ua ->
                assertEquals("prueba", ua)
                urls += url
                ahora += 200 // cada consulta tarda 200 ms
                if (url.contains("/reverse")) "{}" else photon(hospital)
            },
            reloj = { ahora },
            esperar = { esperas += it; ahora += it },
        )
        geo.sugerencias("hospital")
        geo.sugerencias("Hospital")   // repetida (sin importar mayúsculas): no consulta
        geo.sugerencias("ho")         // muy corta: no consulta
        geo.sugerencias("urquiza")
        geo.direccion(-33.01, -58.51) // Nominatim tiene su propio turno
        assertEquals(3, urls.size)
        assertEquals(listOf(500L), esperas)
        assertTrue(urls[0].startsWith("https://photon.komoot.io/api/") && urls[0].contains("bbox="))
    }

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

    @Test fun `la cache olvida lo mas viejo`() {
        val c = Cache<String, Int>(2)
        c["a"] = 1
        c["b"] = 2
        c["c"] = 3
        assertNull(c["a"])
        assertEquals(3, c["c"])
    }

    @Test fun `mis lugares se guardan y se leen igual, y datos rotos no rompen`() {
        val lugares = listOf(
            Lugar(-33.02, -58.54, "Molinari 1865", TipoLugar.GUARDADO),
            Lugar(-33.01, -58.52, "Casa de la tía", TipoLugar.GUARDADO),
        )
        assertEquals(lugares, LugaresRepo.desdeJson(LugaresRepo.aJson(lugares)))
        assertEquals(emptyList<Lugar>(), LugaresRepo.desdeJson("no es json"))
        assertEquals(emptyList<Lugar>(), LugaresRepo.desdeJson(null))
    }
}
