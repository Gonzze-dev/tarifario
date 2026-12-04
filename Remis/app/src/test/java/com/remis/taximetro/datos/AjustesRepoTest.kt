package com.remis.taximetro.datos

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Test

class AjustesRepoTest {

    @Test fun `sin nada guardado el tema sigue al celular`() =
        assertEquals(ModoTema.SISTEMA, mutablePreferencesOf().aModoTema())

    @Test fun `el tema elegido se lee igual`() {
        ModoTema.entries.forEach { modo ->
            assertEquals(modo, mutablePreferencesOf(CLAVE_TEMA to modo.name).aModoTema())
        }
    }

    @Test fun `un valor desconocido vuelve a seguir al celular`() =
        assertEquals(ModoTema.SISTEMA, mutablePreferencesOf(CLAVE_TEMA to "AZUL").aModoTema())
}
