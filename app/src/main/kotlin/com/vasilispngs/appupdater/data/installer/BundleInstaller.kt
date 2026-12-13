package com.vasilispngs.appupdater.data.installer

import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.icu.util.ULocale
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import android.util.DisplayMetrics
import androidx.core.net.toFile
import com.vasilispngs.appupdater.data.appLabel
import com.vasilispngs.appupdater.data.errorCode
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.FailureException
import com.vasilispngs.appupdater.data.model.InstallState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class BundleInstaller(
    private val context: Context,
    private val packageInstaller: PackageInstallerManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val cache by lazy {
        context.cacheDir.apply { listFiles { _, name -> name.startsWith(ARCHIVE_PREFIX) }?.forEach(File::delete) }
    }

    suspend fun install(uri: Uri, isSuggested: (suspend (String, Long) -> Boolean)?, onState: (InstallState) -> Unit) {
        withContext(ioDispatcher) {
            val label = displayName(uri)
            var temporary: File? = null
            try {
                onState(InstallState.Installing(label))
                val (archive, isTemporary) = resolveArchive(uri)
                if (isTemporary) temporary = archive

                val packageName = ZipFile(archive).use { zip ->
                    val apkEntries = apkEntries(zip)
                    val requireUserAction = isSuggested != null &&
                        archivedPackage(zip, archive, apkEntries)?.let { isSuggested(it.packageName, it.longVersionCode) } != true
                    packageInstaller.install(sources(zip, archive, apkEntries), requireUserAction = requireUserAction).getOrThrow()
                }
                onState(context.packageManager.installedApp(packageName, label))
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: FailureException) {
                onState(InstallState.Error(label, exception.failure, exception.errorCode()))
            } catch (exception: IOException) {
                onState(InstallState.Error(label, exception.bundleFailure(), exception.errorCode()))
            } catch (exception: Exception) {
                onState(InstallState.Error(label, Failure.NotInstalled, exception.errorCode()))
            } finally {
                temporary?.delete()
            }
        }
    }

    internal fun resolveArchive(uri: Uri): Pair<File, Boolean> {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val direct = runCatching { uri.toFile() }.getOrNull()?.takeIf(File::isFile)
                ?: throw FailureException(Failure.BadFile)
            return direct to false
        }
        val archive = File(cache, "$ARCHIVE_PREFIX${System.nanoTime()}")
        try {
            copyToCache(uri, archive)
        } catch (exception: Throwable) {
            archive.delete()
            throw exception
        }
        return archive to true
    }

    private fun apkEntries(zip: ZipFile): List<ZipEntry> = zip.entries()
        .asSequence()
        .filter { !it.isDirectory && it.name.endsWith(APK_SUFFIX, ignoreCase = true) }
        .toList()

    private fun sources(zip: ZipFile, archive: File, apkEntries: List<ZipEntry>): List<ApkSource> {
        if (apkEntries.isEmpty()) return listOf(ApkSource(BASE_APK, archive.length()) { archive.inputStream() })

        return selectSplits(apkEntries).map { entry ->
            ApkSource(entry.name.substringAfterLast('/'), entry.size) { zip.getInputStream(entry) }
        }
    }

    internal fun selectSplits(entries: List<ZipEntry>): List<ZipEntry> {
        val required = mutableListOf<ZipEntry>()
        val abis = mutableMapOf<String, MutableList<ZipEntry>>()
        val densities = mutableMapOf<String, MutableList<ZipEntry>>()
        val languages = mutableMapOf<String, MutableList<ZipEntry>>()
        val splitNames = entries.mapTo(HashSet()) { splitName(it.name) }

        entries.forEach { entry ->
            val qualifier = configQualifier(splitName(entry.name), splitNames)
            when {
                qualifier == null -> required += entry
                qualifier in ABIS -> abis.getOrPut(qualifier, ::mutableListOf) += entry
                qualifier in DENSITIES -> densities.getOrPut(qualifier, ::mutableListOf) += entry
                LANGUAGE_PATTERN.matches(qualifier) && qualifier.substringBefore('_') in ISO_LANGUAGES ->
                    languages.getOrPut(normalizeLanguage(qualifier.substringBefore('_')), ::mutableListOf) += entry
                else -> required += entry
            }
        }

        return required + pickAbi(abis) + pickDensity(densities) + pickLanguages(languages)
    }

    private fun splitName(entryName: String): String = entryName.substringAfterLast('/').dropLast(APK_SUFFIX.length)

    private fun configQualifier(fileName: String, splitNames: Set<String>): String? {
        val module = fileName.substringBeforeLast(MODULE_CONFIG_INFIX, "")
        val hyphenModule = fileName.substringBeforeLast('-', "")
        val qualifier = when {
            fileName.startsWith(SPLIT_CONFIG_PREFIX) -> fileName.removePrefix(SPLIT_CONFIG_PREFIX)
            fileName.startsWith(CONFIG_PREFIX) -> fileName.removePrefix(CONFIG_PREFIX)
            module.isNotEmpty() && module in splitNames -> fileName.substringAfterLast(MODULE_CONFIG_INFIX)
            hyphenModule.isNotEmpty() && (hyphenModule in splitNames || "$hyphenModule-$MASTER_SPLIT" in splitNames) ->
                fileName.substringAfterLast('-')
            else -> return null
        }
        return qualifier.lowercase(Locale.ROOT).replace('-', '_').takeIf { it != MASTER_SPLIT && it != NO_DENSITY }
    }

    private fun pickAbi(abis: Map<String, List<ZipEntry>>): List<ZipEntry> {
        if (abis.isEmpty()) return emptyList()
        val supported = Build.SUPPORTED_ABIS.map { it.lowercase(Locale.ROOT).replace('-', '_') }
        return supported.firstNotNullOfOrNull { abis[it] } ?: throw FailureException(Failure.Incompatible)
    }

    private fun pickDensity(densities: Map<String, List<ZipEntry>>): List<ZipEntry> {
        if (densities.isEmpty()) return emptyList()
        val deviceDensity = context.resources.displayMetrics.densityDpi
        val available = densities.keys.mapNotNull { key -> DENSITIES[key]?.let { key to it } }
        val best = available.filter { it.second >= deviceDensity }.minByOrNull { it.second }
            ?: available.maxByOrNull { it.second }
            ?: return emptyList()
        return densities.getValue(best.first)
    }

    private fun pickLanguages(languages: Map<String, List<ZipEntry>>): List<ZipEntry> {
        if (languages.isEmpty()) return emptyList()
        val locales = context.resources.configuration.locales
        val deviceLanguages = (0 until locales.size())
            .map { normalizeLanguage(locales.get(it).language.lowercase(Locale.ROOT)) }
            .toSet()
        val matching = languages.filterKeys { it in deviceLanguages }.values.flatten()
        return matching.ifEmpty { languages[FALLBACK_LANGUAGE] ?: languages.values.flatten() }
    }

    private fun normalizeLanguage(code: String): String = when (code) {
        "in" -> "id"
        "iw" -> "he"
        "ji" -> "yi"
        else -> code
    }

    internal fun archivedPackage(zip: ZipFile, archive: File, apkEntries: List<ZipEntry> = apkEntries(zip)): PackageInfo? {
        if (apkEntries.isEmpty()) return archivedPackage(archive)
        val splitNames = apkEntries.mapTo(HashSet()) { splitName(it.name) }
        val candidates = apkEntries
            .filter { configQualifier(splitName(it.name), splitNames) == null }
            .sortedWith(
                compareByDescending<ZipEntry> { it.name.substringAfterLast('/').equals(BASE_APK, ignoreCase = true) }
                    .thenByDescending { '.' in splitName(it.name) && !splitName(it.name).startsWith(SPLIT_PREFIX) }
            )
        val file = File(cache, "$ARCHIVE_PREFIX${System.nanoTime()}$APK_SUFFIX")
        return try {
            candidates.firstNotNullOfOrNull { entry ->
                zip.getInputStream(entry).use { input -> file.outputStream().use { input.copyTo(it, COPY_BUFFER_SIZE) } }
                archivedPackage(file)
            }
        } finally {
            file.delete()
        }
    }

    private fun archivedPackage(file: File): PackageInfo? =
        context.packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))

    private fun copyToCache(uri: Uri, target: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw FailureException(Failure.BadFile)
        input.use { source -> target.outputStream().use { output -> source.copyTo(output, COPY_BUFFER_SIZE) } }
    }

    private fun displayName(uri: Uri): String {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        val name = runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return name ?: uri.lastPathSegment.orEmpty()
    }

    private companion object {
        const val APK_SUFFIX = ".apk"
        const val ARCHIVE_PREFIX = "bundle_"
        const val BASE_APK = "base.apk"
        const val SPLIT_PREFIX = "split_"
        const val SPLIT_CONFIG_PREFIX = "split_config."
        const val CONFIG_PREFIX = "config."
        const val MODULE_CONFIG_INFIX = ".config."
        const val MASTER_SPLIT = "master"
        const val NO_DENSITY = "nodpi"
        const val FALLBACK_LANGUAGE = "en"
        val ABIS = setOf("armeabi", "armeabi_v7a", "arm64_v8a", "x86", "x86_64", "riscv64")
        val DENSITIES = mapOf(
            "ldpi" to DisplayMetrics.DENSITY_LOW,
            "mdpi" to DisplayMetrics.DENSITY_MEDIUM,
            "tvdpi" to DisplayMetrics.DENSITY_TV,
            "hdpi" to DisplayMetrics.DENSITY_HIGH,
            "xhdpi" to DisplayMetrics.DENSITY_XHIGH,
            "xxhdpi" to DisplayMetrics.DENSITY_XXHIGH,
            "xxxhdpi" to DisplayMetrics.DENSITY_XXXHIGH
        )
        val LANGUAGE_PATTERN = Regex("[a-z]{2,3}(_[a-z0-9]{2,8})*")
        val ISO_LANGUAGES = ULocale.getISOLanguages().mapTo(HashSet(), String::lowercase) + setOf("in", "iw", "ji")
    }
}

internal fun IOException.bundleFailure(): Failure =
    if ((cause as? ErrnoException)?.errno == OsConstants.ENOSPC) Failure.Storage else Failure.BadFile

internal fun PackageManager.installedApp(packageName: String, fallbackName: String): InstallState.Success =
    runCatching { getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)) }
        .getOrNull()
        ?.let { InstallState.Success(appLabel(packageName), updated = it.lastUpdateTime > it.firstInstallTime) }
        ?: InstallState.Success(fallbackName, updated = false)
