package com.vasilispngs.appupdater.data.api

import com.vasilispngs.appupdater.data.model.ApkMirrorApk
import com.vasilispngs.appupdater.data.model.ApkMirrorApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

internal class HttpStatusException(val status: Int) : IOException("HTTP $status")

data class ApkMirrorQuery(
    val packageName: String,
    val signature: String? = null,
    val version: String? = null
)

class ApkMirrorClient(private val userAgent: String) {

    suspend fun appExists(queries: List<ApkMirrorQuery>): List<ApkMirrorApp> {
        val payload = buildRequestBody(queries)

        val request = Request.Builder()
            .url(APP_EXISTS_URL)
            .header("User-Agent", userAgent)
            .header("Authorization", AUTHORIZATION)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        currentCoroutineContext().ensureActive()
        val call = SharedHttpClient.instance.newCall(request)
        val onCancel = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) call.cancel()
        }
        val body = try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw HttpStatusException(response.code)
                response.body.string()
            }
        } catch (exception: IOException) {
            currentCoroutineContext().ensureActive()
            throw exception
        } finally {
            onCancel?.dispose()
        }

        return parseApps(JSONObject(body).optJSONArray("data"))
    }

    private fun buildRequestBody(queries: List<ApkMirrorQuery>): String {
        val pnames = JSONArray().apply {
            queries.forEach { query ->
                if (query.signature == null && query.version == null) {
                    put(query.packageName)
                } else {
                    put(
                        JSONObject()
                            .put("pname", query.packageName)
                            .apply {
                                query.signature?.let { put("signature", it) }
                                query.version?.let { put("version", it) }
                            }
                    )
                }
            }
        }
        return JSONObject()
            .put("pnames", pnames)
            .put("exclude", JSONArray(EXCLUDED_CHANNELS))
            .toString()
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
