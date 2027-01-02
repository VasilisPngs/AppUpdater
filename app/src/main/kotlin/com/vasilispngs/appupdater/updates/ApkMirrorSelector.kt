package com.vasilispngs.appupdater.updates

import android.util.DisplayMetrics
import com.vasilispngs.appupdater.data.InstalledApp
import com.vasilispngs.appupdater.data.isStableRelease
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Locale

internal class MirrorCandidate(val apk: ApkMirrorApk, val versionName: String, val publishedAt: Long?)

internal class ApkMirrorSelector(
    private val sdk: Int,
    abis: List<String>,
    densityDpi: Int,
    private val isTelevision: Boolean,
    private val isAutomotive: Boolean,
    private val isDesktop: Boolean
) {
    private val abis = abis.map { it.lowercase(Locale.ROOT) }
    private val densityBucket = DENSITY_BUCKETS.firstOrNull { it >= densityDpi } ?: DENSITY_BUCKETS.last()

    fun isFormFactorShadowed(app: ApkMirrorApp, installed: InstalledApp, requiresTelevisionBuild: Boolean): Boolean {
        if (app.versionName.isBlank() || !isStableRelease(app.versionName)) return false
        if (isInstalledVersion(versionNumbers(app.versionName), versionNumbers(installed.versionName))) return false
        if (!isDesktop && app.name.trim().endsWith(DESKTOP_APP, ignoreCase = true)) return true
        return app.apks.isNotEmpty() && app.apks.none { matchesFormFactor(it, requiresTelevisionBuild) }
    }

    fun select(app: ApkMirrorApp, installed: InstalledApp, requiresTelevisionBuild: Boolean): MirrorCandidate? {
        if (!isDesktop && app.name.trim().endsWith(DESKTOP_APP, ignoreCase = true)) return null
        if (!isStableRelease(app.versionName)) return null
        val releaseNumbers = versionNumbers(app.versionName)
        if (isInstalledVersion(releaseNumbers, versionNumbers(installed.versionName))) return null
        val installedFlavour = installedFlavour(installed.versionName)
        val builds = app.apks
            .asSequence()
            .filter { it.minimumApi <= sdk }
            .filter { isStableLink(it.link, releaseNumbers) }
            .filter { matchesFlavour(it, installedFlavour, releaseNumbers) }
            .filter { matchesFormFactor(it, requiresTelevisionBuild) }
            .filter { matchesSignature(it, installed) }
            .toList()
        if (builds.isEmpty()) return null
        val sdkFamilies = builds.groupBy(ApkMirrorApk::minimumApi)
        val hasSeparateSdkFamilies = sdkFamilies.size > 1 &&
            builds.groupBy(ApkMirrorApk::versionCode).values.all { group ->
                group.map(ApkMirrorApk::minimumApi).distinct().size == 1
            }
        val candidates = if (hasSeparateSdkFamilies) {
            val families = sdkFamilies.keys.toSortedSet()
            val lowestFamily = families.first()
            val family = when {
                installed.minSdk < lowestFamily -> lowestFamily
                installed.minSdk in families -> installed.minSdk
                else -> return null
            }
            sdkFamilies.getValue(family)
        } else {
            builds
        }
        val apk = candidates
            .asSequence()
            .filter { it.versionCode > installed.versionCode }
            .filter { abiRank(it) != UNSUPPORTED_ABI }
            .minWithOrNull(
                compareBy<ApkMirrorApk> { densityRank(it) == FOREIGN_DENSITY_RANK }
                    .thenBy(::abiRank)
                    .thenByDescending { variantSuffix(it.versionCode, installed.versionCode) }
                    .thenBy(::densityRank)
                    .thenByDescending(ApkMirrorApk::versionCode)
                    .thenByDescending { it.minimumApi == installed.minSdk }
                    .thenByDescending(ApkMirrorApk::minimumApi)
            ) ?: return null
        return MirrorCandidate(
            apk = apk,
            versionName = fullVersionName(apk, app.versionName),
            publishedAt = publishedAt(apk.publishDate.ifBlank { app.publishDate })
        )
    }

    private fun isInstalledVersion(releaseNumbers: List<String>, installedNumbers: List<String>): Boolean {
        val last = releaseNumbers.lastIndex
        if (last < 0 || installedNumbers.size <= last) return false
        if (installedNumbers.subList(0, last) != releaseNumbers.subList(0, last)) return false
        val releaseLast = releaseNumbers[last]
        val installedLast = installedNumbers[last]
        return installedLast == releaseLast ||
            (releaseLast.length >= SHORTENED_BUILD_MIN_DIGITS &&
                releaseLast.all(Char::isDigit) &&
                installedLast.all(Char::isDigit) &&
                installedLast.startsWith(releaseLast))
    }

    private fun variantSuffix(versionCode: Long, installedVersionCode: Long): Int {
        var candidate = versionCode
        var current = installedVersionCode
        var matched = 0
        while (candidate > 0 && current > 0 && candidate % 10 == current % 10) {
            matched++
            candidate /= 10
            current /= 10
        }
        return if (matched >= MIN_VARIANT_SUFFIX) matched else 0
    }

    private fun fullVersionName(apk: ApkMirrorApk, releaseVersion: String): String {
        val description = apk.description.trim().substringBefore('\n').trim()
        val detailed = releaseVersion.isNotEmpty() &&
            description.startsWith(releaseVersion) &&
            description.length <= MAX_VERSION_NAME
        return if (detailed) description else releaseVersion
    }

    private fun abiRank(apk: ApkMirrorApk): Int {
        if (apk.architectures.isEmpty() || apk.architectures.any { it in UNIVERSAL_ARCHITECTURES }) return UNIVERSAL_ABI_RANK
        return apk.architectures.minOf { architecture ->
            when (val index = abis.indexOf(architecture.lowercase(Locale.ROOT))) {
                -1 -> UNSUPPORTED_ABI
                0 -> PRIMARY_ABI_RANK
                else -> index + 1
            }
        }
    }

    private fun densityRank(apk: ApkMirrorApk): Int {
        if (apk.densities.isEmpty() || NO_DENSITY in apk.densities) return UNIVERSAL_DENSITY_RANK
        val ranges = apk.densities.mapNotNull(::densityRange)
        return when {
            ranges.isEmpty() -> UNIVERSAL_DENSITY_RANK
            ranges.any { it.first == it.last && it.first == densityBucket } -> MATCHING_DENSITY_RANK
            ranges.any { it.first < it.last && densityBucket in it } -> UNIVERSAL_DENSITY_RANK
            else -> FOREIGN_DENSITY_RANK
        }
    }

    private fun densityRange(density: String): IntRange? {
        val bounds = density.removeSuffix(DPI_SUFFIX).split('-').map { it.trim().toIntOrNull() ?: return null }
        return when (bounds.size) {
            1 -> bounds[0]..bounds[0]
            2 -> bounds[0]..bounds[1]
            else -> null
        }
    }

    private fun matchesFormFactor(apk: ApkMirrorApk, requiresTelevisionBuild: Boolean): Boolean = when {
        WEAR_STANDALONE in apk.capabilities -> false
        !isAutomotive && AUTOMOTIVE_REQUIRED in apk.capabilities -> false
        !isDesktop && DESKTOP_REQUIRED in apk.capabilities -> false
        requiresTelevisionBuild -> LEANBACK in apk.capabilities || LEANBACK_STANDALONE in apk.capabilities
        isTelevision -> true
        else -> LEANBACK_STANDALONE !in apk.capabilities
    }

    private fun matchesFlavour(apk: ApkMirrorApk, installedFlavour: String?, releaseNumbers: List<String>): Boolean {
        if (installedFlavour == null) return true
        val apkFlavour = flavour(variantTokens(apk.link, releaseNumbers)) ?: return true
        return apkFlavour == installedFlavour
    }

    private fun matchesSignature(apk: ApkMirrorApk, installed: InstalledApp): Boolean = when {
        apk.signatureSha256s.isNotEmpty() && installed.signatureSha256s.isNotEmpty() ->
            installed.signatureSha256s.all { it in apk.signatureSha256s }
        apk.signatureSha1s.isNotEmpty() && installed.signatureSha1s.isNotEmpty() ->
            installed.signatureSha1s.all { it in apk.signatureSha1s }
        installed.signatureSha256s.isNotEmpty() || installed.signatureSha1s.isNotEmpty() -> false
        else -> true
    }

    private fun versionNumbers(version: String): List<String> = versionTokens(version).mapNotNull(::versionNumber)

    private fun versionTokens(version: String): List<String> = version.lowercase(Locale.ROOT).split(*VERSION_SEPARATORS)

    private fun versionNumber(token: String): String? {
        val candidate = token.removePrefix(VERSION_PREFIX)
        val numeric = if (candidate.firstOrNull()?.isDigit() == true) {
            candidate
        } else {
            val separator = candidate.indexOf('_')
            if (separator > 0 && candidate.substring(0, separator).all(Char::isLetter)) {
                candidate.substring(separator + 1)
            } else {
                return null
            }
        }
        return numeric.takeIf { it.firstOrNull()?.isDigit() == true }?.replaceFirst(LEADING_ZEROS, "")
    }

    private fun installedFlavour(versionName: String): String? {
        val tokens = versionTokens(versionName)
        return flavour(tokens.subList(tokens.indexOfLast { versionNumber(it) != null } + 1, tokens.size))
    }

    private fun variantTokens(link: String, numbers: List<String>): List<String> {
        if (numbers.isEmpty()) return emptyList()
        val tokens = slugTokens(link.trimEnd('/').substringAfterLast('/'))
        var matched = 0
        tokens.forEachIndexed { index, token ->
            if (versionNumber(token) == numbers[matched] && ++matched == numbers.size) return tokens.drop(index + 1)
        }
        return emptyList()
    }

    private fun flavour(tokens: List<String>): String? = tokens.firstOrNull { token ->
        token.isNotEmpty() && token.all { it.isLetter() || it == '_' } && token !in NEUTRAL_TOKENS
    }

    private fun isStableLink(link: String, releaseNumbers: List<String>): Boolean {
        val normalized = apkMirrorUrl(link) ?: return false
        return normalized
            .substringAfter(APKMIRROR_PATH_PREFIX, "")
            .split('/')
            .drop(2)
            .all { isStableRelease(versionPart(it, releaseNumbers)) }
    }

    private fun versionPart(slug: String, releaseNumbers: List<String>): String {
        val tokens = slugTokens(slug)
        val first = releaseNumbers.firstOrNull() ?: return slug
        val start = tokens.indexOfFirst { versionNumber(it) == first }
        return if (start < 0) slug else tokens.subList(start, tokens.size).joinToString("-")
    }

    private fun slugTokens(slug: String): List<String> = slug.lowercase(Locale.ROOT).split('-')

    private fun publishedAt(value: String): Long? {
        val text = value.trim().replace(' ', 'T')
        if (text.isEmpty()) return null
        return runCatching { OffsetDateTime.parse(text).toInstant() }
            .recoverCatching { LocalDateTime.parse(text).toInstant(ZoneOffset.UTC) }
            .recoverCatching { LocalDate.parse(text).atStartOfDay(ZoneOffset.UTC).toInstant() }
            .getOrNull()
            ?.toEpochMilli()
    }

    private companion object {
        const val APKMIRROR_PATH_PREFIX = "/apk/"
        const val NO_DENSITY = "nodpi"
        const val DPI_SUFFIX = "dpi"
        const val MAX_VERSION_NAME = 60
        const val PRIMARY_ABI_RANK = 0
        const val UNIVERSAL_ABI_RANK = 1
        const val UNSUPPORTED_ABI = Int.MAX_VALUE
        const val MATCHING_DENSITY_RANK = 0
        const val UNIVERSAL_DENSITY_RANK = 1
        const val FOREIGN_DENSITY_RANK = 2
        const val MIN_VARIANT_SUFFIX = 2
        const val SHORTENED_BUILD_MIN_DIGITS = 5
        const val WEAR_STANDALONE = "wear_standalone"
        const val LEANBACK = "leanback"
        const val LEANBACK_STANDALONE = "leanback_standalone"
        const val AUTOMOTIVE_REQUIRED = "android_automotive_required"
        const val DESKTOP_REQUIRED = "desktop_required"
        const val DESKTOP_APP = "(Desktop)"
        const val VERSION_PREFIX = "v"
        val LEADING_ZEROS = Regex("^0+(?=\\d)")
        val UNIVERSAL_ARCHITECTURES = setOf("universal", "noarch")
        val VERSION_SEPARATORS = charArrayOf('.', '-', '+', ' ', '(', ')', '[', ']')
        val NEUTRAL_TOKENS = setOf("android", "apk", "bundle", "download", "arm", "armeabi", "universal", "noarch", "nodpi")
        val DENSITY_BUCKETS = listOf(
            DisplayMetrics.DENSITY_LOW,
            DisplayMetrics.DENSITY_MEDIUM,
            DisplayMetrics.DENSITY_TV,
            DisplayMetrics.DENSITY_HIGH,
            DisplayMetrics.DENSITY_XHIGH,
            DisplayMetrics.DENSITY_XXHIGH,
            DisplayMetrics.DENSITY_XXXHIGH
        )
    }
}

private const val APKMIRROR_HTTPS_ORIGIN = "https://www.apkmirror.com"
private const val APKMIRROR_HTTP_ORIGIN = "http://www.apkmirror.com"

internal fun apkMirrorUrl(link: String): String? {
    val trimmed = link.trim()
    if (trimmed.isEmpty()) return null
    return when {
        trimmed.startsWith("$APKMIRROR_HTTPS_ORIGIN/", ignoreCase = true) ->
            APKMIRROR_HTTPS_ORIGIN + trimmed.substring(APKMIRROR_HTTPS_ORIGIN.length)
        trimmed.startsWith("$APKMIRROR_HTTP_ORIGIN/", ignoreCase = true) ->
            APKMIRROR_HTTPS_ORIGIN + trimmed.substring(APKMIRROR_HTTP_ORIGIN.length)
        trimmed.startsWith("/") && !trimmed.startsWith("//") -> APKMIRROR_HTTPS_ORIGIN + trimmed
        "://" !in trimmed && !trimmed.startsWith("//") -> "$APKMIRROR_HTTPS_ORIGIN/$trimmed"
        else -> null
    }
}
