package com.vasilispngs.appupdater.data

import android.content.pm.PackageManager
import java.util.Locale

data class InstalledApp(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val signatureSha1s: Set<String>,
    val signatureSha256s: Set<String>,
    val historySha1s: Set<String>,
    val isEnabled: Boolean,
    val isTelevisionBuild: Boolean,
    val historySha256s: Set<String> = emptySet()
)

data class AppUpdateInfo(
    val packageName: String,
    val appName: String,
    val newVersionName: String,
    val newVersionCode: Long,
    val publishedAt: Long?,
    val apkMirrorUrl: String?,
    val playAvailable: Boolean,
    val playUpdate: PlayVersion?
)

data class PlayVersion(val name: String, val code: Long, val paid: Boolean = false)

sealed interface Failure {
    data object Blocked : Failure
    data object Conflict : Failure
    data object Incompatible : Failure
    data object Invalid : Failure
    data object Storage : Failure
    data object NotInstalled : Failure
    data object BadFile : Failure
    data class MissingLibrary(val library: String) : Failure
    data object NotOffered : Failure
    data object PlayUnavailable : Failure
    data object PlayUnreachable : Failure
    data object Unverified : Failure
}

class FailureException(val failure: Failure, cause: Throwable? = null) : Exception(cause)

private val PreReleaseMarker =
    Regex("(?:alpha|beta|(?<![a-z])(?:canary|dev|preview))(?![a-z])", RegexOption.IGNORE_CASE)

internal fun isStableRelease(value: String): Boolean =
    value.isBlank() || !PreReleaseMarker.containsMatchIn(value)

internal fun PackageManager.appLabel(packageName: String): String = runCatching {
    getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        .loadLabel(this)
        .toString()
        .trim()
}.getOrNull()?.ifEmpty { null } ?: packageName

internal val NEWEST_FIRST = compareByDescending<AppUpdateInfo> { it.publishedAt ?: Long.MIN_VALUE }
    .thenBy { it.appName.lowercase(Locale.ROOT) }

internal fun List<AppUpdateInfo>.pending(apps: List<InstalledApp>): List<AppUpdateInfo> {
    val versions = apps.associate { it.packageName to it.versionCode }
    return mapNotNull { update ->
        val installed = versions[update.packageName] ?: return@mapNotNull null
        if (update.newVersionCode <= installed) return@mapNotNull null
        val play = update.playUpdate?.takeIf { it.code > installed }
        if (play == null && update.apkMirrorUrl == null) return@mapNotNull null
        if (play == update.playUpdate) update else update.copy(playUpdate = play)
    }
}

internal fun List<AppUpdateInfo>.visible(
    apps: List<InstalledApp>,
    includeDisabled: Boolean,
    ignored: Set<String>
): List<AppUpdateInfo> {
    val eligible = apps.asSequence()
        .filter { (includeDisabled || it.isEnabled) && it.packageName !in ignored }
        .mapTo(HashSet()) { it.packageName }
    return pending(apps).filter { it.packageName in eligible }
}

internal fun List<AppUpdateInfo>.mergeScan(
    checkedPackages: Set<String>,
    found: List<AppUpdateInfo>
): List<AppUpdateInfo> = (filterNot { it.packageName in checkedPackages } + found).sortedWith(NEWEST_FIRST)

internal fun List<AppUpdateInfo>.offersFromApkMirror(packageName: String, versionCode: Long): Boolean =
    any { it.packageName == packageName && it.apkMirrorUrl != null && it.newVersionCode == versionCode }
