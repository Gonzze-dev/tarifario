package com.remis.taximetro.red

import org.json.JSONObject

/** Dónde se publican las versiones (GitHub Releases del repositorio). */
internal const val URL_ULTIMA_VERSION = "https://api.github.com/repos/Gonzze-dev/tarifario/releases/latest"

/** Una versión publicada, con el enlace para bajar su APK. */
data class VersionPublicada(val version: String, val urlApk: String)

/** Lee la respuesta de GitHub para la última versión. Null si no trae un APK adjunto. */
internal fun leerUltimaVersion(json: String): VersionPublicada? {
    val o = JSONObject(json)
    val version = o.optString("tag_name").removePrefix("v").trim()
    if (version.isEmpty()) return null
    val adjuntos = o.optJSONArray("assets") ?: return null
    for (i in 0 until adjuntos.length()) {
        val a = adjuntos.getJSONObject(i)
        val url = a.optString("browser_download_url")
        if (a.optString("name").endsWith(".apk") && url.startsWith("https://")) return VersionPublicada(version, url)
    }
    return null
}

/**
 * Si [publicada] es más nueva que [instalada], comparando número por número: "1.10" es más nueva que "1.9"
 * y "1.0" es igual a "1.0.0". Lo que va después de un guion no cuenta ("1.0-prueba" es "1.0").
 */
internal fun esMasNueva(publicada: String, instalada: String): Boolean {
    fun numeros(v: String) = v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val a = numeros(publicada)
    val b = numeros(instalada)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}
