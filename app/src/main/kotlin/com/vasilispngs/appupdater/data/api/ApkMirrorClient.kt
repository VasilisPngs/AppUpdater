package com.vasilispngs.appupdater.data.api

import com.vasilispngs.appupdater.data.HttpStatusException
import com.vasilispngs.appupdater.data.model.ApkMirrorApk
import com.vasilispngs.appupdater.data.model.ApkMirrorApp
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class ApkMirrorClient(private val userAgent: String) {

    fun appExists(packageNames: List<String>): List<ApkMirrorApp> {
        val payload = JSONObject()
            .put("pnames", JSONArray(packageNames))
            .put("exclude", JSONArray(EXCLUDED_CHANNELS))
            .toString()

        val request = Request.Builder()
            .url(APP_EXISTS_URL)
            .header("User-Agent", userAgent)
            .header("Authorization", AUTHORIZATION)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val body = SharedHttpClient.instance.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            response.body.string()
        }

        return parseApps(JSONObject(body).optJSONArray("data"))
    }

    private fun parseApps(data: JSONArray?): List<ApkMirrorApp> {
        if (data == null) return emptyList()
        return (0 until data.length()).mapNotNull { index ->
            val entry = data.optJSONObject(index) ?: return@mapNotNull null
            if (!entry.optBoolean("exists")) return@mapNotNull null

            val release = entry.optJSONObject("release")

            ApkMirrorApp(
                packageName = entry.stringOrEmpty("pname"),
                name = entry.optJSONObject("app")?.stringOrEmpty("name").orEmpty(),
                versionName = release?.stringOrEmpty("version").orEmpty(),
                publishDate = release?.stringOrEmpty("publish_date").orEmpty(),
                apks = parseApks(entry.optJSONArray("apks"))
            )
        }
    }

    private fun parseApks(apks: JSONArray?): List<ApkMirrorApk> {
        if (apks == null) return emptyList()
        return (0 until apks.length()).mapNotNull { index ->
            val entry = apks.optJSONObject(index) ?: return@mapNotNull null

            ApkMirrorApk(
                versionCode = entry.optLong("version_code"),
                description = entry.stringOrEmpty("description"),
                link = entry.stringOrEmpty("link"),
                publishDate = entry.stringOrEmpty("publish_date"),
                architectures = parseStrings(entry.optJSONArray("arches")),
                densities = parseStrings(entry.optJSONArray("dpis")),
                minimumApi = entry.stringOrEmpty("minapi").toIntOrNull() ?: 0,
                capabilities = parseStrings(entry.optJSONArray("capabilities")),
                signatureSha1s = parseStrings(entry.optJSONArray("signatures-sha1")),
                signatureSha256s = parseStrings(entry.optJSONArray("signatures-sha256"))
            )
        }
    }

    private fun parseStrings(values: JSONArray?): List<String> {
        if (values == null) return emptyList()
        return (0 until values.length()).mapNotNull { index ->
            if (values.isNull(index)) null else values.optString(index).lowercase(Locale.ROOT).ifBlank { null }
        }
    }

    private fun JSONObject.stringOrEmpty(name: String): String = if (isNull(name)) "" else optString(name)

    private companion object {
        const val APP_EXISTS_URL = "https://www.apkmirror.com/wp-json/apkm/v1/app_exists/"
        const val AUTHORIZATION = "Basic YXBpLWFwa3VwZGF0ZXI6cm01cmNmcnVVakt5MDRzTXB5TVBKWFc4"
        val EXCLUDED_CHANNELS = listOf("alpha", "beta")
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
