package com.remis.taximetro.red

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActualizacionTest {

    @Test fun `compara las versiones número por número`() {
        assertTrue(esMasNueva("1.1", "1.0"))
        assertTrue(esMasNueva("1.10", "1.9"))
        assertTrue(esMasNueva("2.0", "1.9.9"))
        assertTrue(esMasNueva("v1.0", "0.1"))
        assertFalse(esMasNueva("1.0", "1.0"))
        assertFalse(esMasNueva("1.0.0", "1.0"))
        assertFalse(esMasNueva("1.0", "1.1"))
        assertFalse(esMasNueva("1.9", "1.10"))
    }

    @Test fun `lo que va después del guion no cuenta`() {
        assertFalse(esMasNueva("1.0", "1.0-prueba"))
        assertTrue(esMasNueva("1.1", "1.0-prueba"))
    }

    @Test fun `lee la versión y el APK de la respuesta de GitHub`() {
        val json = """
            {"tag_name": "v1.2", "name": "Remis 1.2", "assets": [
              {"name": "notas.txt", "browser_download_url": "https://github.com/x/notas.txt"},
              {"name": "Remis.apk", "browser_download_url": "https://github.com/Gonzze-dev/tarifario/releases/download/v1.2/Remis.apk"}
            ]}
        """.trimIndent()
        assertEquals(
            VersionPublicada("1.2", "https://github.com/Gonzze-dev/tarifario/releases/download/v1.2/Remis.apk"),
            leerUltimaVersion(json),
        )
    }

    @Test fun `sin APK adjunto o sin versión no hay nada para actualizar`() {
        assertNull(leerUltimaVersion("""{"tag_name": "v1.2", "assets": []}"""))
        assertNull(leerUltimaVersion("""{"tag_name": "v1.2"}"""))
        assertNull(leerUltimaVersion("""{"assets": [{"name": "Remis.apk", "browser_download_url": "https://a/Remis.apk"}]}"""))
        assertNull(leerUltimaVersion("""{"tag_name": "v1.2", "assets": [{"name": "Remis.apk", "browser_download_url": "http://a/Remis.apk"}]}"""))
    }
}
