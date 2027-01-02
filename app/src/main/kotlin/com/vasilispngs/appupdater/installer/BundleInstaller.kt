package com.vasilispngs.appupdater.installer

import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.icu.util.ULocale
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import android.util.DisplayMetrics
import androidx.core.net.toFile
import com.vasilispngs.appupdater.data.Failure
import com.vasilispngs.appupdater.data.FailureException
import com.vasilispngs.appupdater.data.appLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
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

    suspend fun cleanStale() {
        withContext(ioDispatcher) { val _ = cache }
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
                val _ = deleteFromDownloads(uri, archive, label)
                onState(context.packageManager.installedApp(packageName, label))
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: FailureException) {
                onState(InstallState.Error(label, exception.failure))
            } catch (exception: IOException) {
                onState(InstallState.Error(label, exception.bundleFailure()))
            } catch (_: Exception) {
                onState(InstallState.Error(label, Failure.NotInstalled))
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

    internal fun apkEntries(zip: ZipFile): List<ZipEntry> {
        if (zip.getEntry(ANDROID_MANIFEST) != null) return emptyList()
        return zip.entries()
            .asSequence()
            .filter { !it.isDirectory && !isMetadataEntry(it.name) && it.name.endsWith(APK_SUFFIX, ignoreCase = true) }
            .toList()
    }

    internal fun sources(zip: ZipFile, archive: File, apkEntries: List<ZipEntry>): List<ApkSource> {
        if (apkEntries.isEmpty()) {
            if (zip.getEntry(ANDROID_MANIFEST) == null) throw FailureException(Failure.BadFile)
            return listOf(ApkSource(BASE_APK, archive.length()) { archive.inputStream() })
        }

        val seen = HashMap<String, Int>()
        return selectSplits(apkEntries).map { entry ->
            val raw = entryFileName(entry.name).replace('\u0000', '_')
            val count = seen.merge(raw, 1, Int::plus) ?: 1
            val name = if (count == 1) raw else "${count}_$raw"
            ApkSource(name, entry.size) { zip.getInputStream(entry) }
        }
    }

    internal fun selectSplits(entries: List<ZipEntry>): List<ZipEntry> {
        val required = mutableListOf<ZipEntry>()
        val abis = mutableMapOf<String, MutableList<ZipEntry>>()
        val densitiesByModule = linkedMapOf<String, MutableMap<String, MutableList<ZipEntry>>>()
        val languagesByModule = linkedMapOf<String, MutableMap<String, MutableList<ZipEntry>>>()
        val splitNames = entries.mapTo(HashSet()) { splitName(it.name) }

        entries.forEach { entry ->
            val config = configQualifier(splitName(entry.name), splitNames)
            when {
                config == null -> required += entry
                config.qualifier in ABIS -> abis.getOrPut(config.qualifier, ::mutableListOf) += entry
                config.qualifier in DENSITIES -> densitiesByModule
                    .getOrPut(config.module, ::mutableMapOf)
                    .getOrPut(config.qualifier, ::mutableListOf) += entry
                LANGUAGE_PATTERN.matches(config.qualifier) && config.qualifier.substringBefore('_') in ISO_LANGUAGES ->
                    languagesByModule
                        .getOrPut(config.module, ::mutableMapOf)
                        .getOrPut(normalizeLanguage(config.qualifier.substringBefore('_')), ::mutableListOf) += entry
                else -> required += entry
            }
        }

        val selectedDensities = densitiesByModule.values.flatMap(::pickDensity)
        val selectedLanguages = languagesByModule.values.flatMap(::pickLanguages)
        return required + pickAbi(abis) + selectedDensities + selectedLanguages
    }

    private fun entryFileName(entryName: String): String =
        entryName.substringAfterLast('/').substringAfterLast('\\')

    private fun isMetadataEntry(entryName: String): Boolean {
        val normalized = entryName.replace('\\', '/')
        return normalized.startsWith(MACOSX_PREFIX) ||
            MACOSX_SEGMENT in normalized ||
            entryFileName(entryName).startsWith(APPLE_DOUBLE_PREFIX)
    }

    private fun splitName(entryName: String): String = entryFileName(entryName).dropLast(APK_SUFFIX.length)

    private class SplitConfig(val module: String, val qualifier: String)

    private fun configQualifier(fileName: String, splitNames: Set<String>): SplitConfig? {
        val module = fileName.substringBeforeLast(MODULE_CONFIG_INFIX, "")
        val hyphenModule = fileName.substringBeforeLast('-', "")
        val (owner, rawQualifier) = when {
            fileName.startsWith(SPLIT_CONFIG_PREFIX) -> "" to fileName.removePrefix(SPLIT_CONFIG_PREFIX)
            fileName.startsWith(CONFIG_PREFIX) -> "" to fileName.removePrefix(CONFIG_PREFIX)
            module.isNotEmpty() && module in splitNames -> module to fileName.substringAfterLast(MODULE_CONFIG_INFIX)
            hyphenModule.isNotEmpty() && (hyphenModule in splitNames || "$hyphenModule-$MASTER_SPLIT" in splitNames) ->
                hyphenModule to fileName.substringAfterLast('-')
            else -> return hyphenatedQualifier(fileName, splitNames)
        }
        val qualifier = rawQualifier.lowercase(Locale.ROOT).replace('-', '_')
            .takeIf { it != MASTER_SPLIT && it != NO_DENSITY }
            ?: return null
        return SplitConfig(owner, qualifier)
    }

    private fun hyphenatedQualifier(fileName: String, splitNames: Set<String>): SplitConfig? {
        var dash = fileName.indexOf('-')
        while (dash > 0) {
            val prefix = fileName.substring(0, dash)
            if (prefix in splitNames || "$prefix-$MASTER_SPLIT" in splitNames) {
                val candidate = fileName.substring(dash + 1).lowercase(Locale.ROOT).replace('-', '_')
                if (candidate in ABIS || candidate in DENSITIES ||
                    (REGION_LANGUAGE_PATTERN.matches(candidate) && candidate.substringBefore('_') in ISO_LANGUAGES)
                ) {
                    return SplitConfig(prefix, candidate)
                }
            }
            dash = fileName.indexOf('-', dash + 1)
        }
        return null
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

    private fun archivedPackage(zip: ZipFile, archive: File, apkEntries: List<ZipEntry>): PackageInfo? {
        if (apkEntries.isEmpty()) return archivedPackage(archive)
        val splitNames = apkEntries.mapTo(HashSet()) { splitName(it.name) }
        val candidates = apkEntries
            .filter { configQualifier(splitName(it.name), splitNames) == null }
            .sortedWith(
                compareByDescending<ZipEntry> { entryFileName(it.name).equals(BASE_APK, ignoreCase = true) }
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

    internal fun deleteFromDownloads(
        uri: Uri,
        archive: File,
        displayName: String,
        downloadsDir: File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    ): Boolean = runCatching {
        when (uri.scheme) {
            ContentResolver.SCHEME_FILE -> {
                val target = uri.toFile()
                if (target.isInside(downloadsDir) && target.delete()) {
                    MediaScannerConnection.scanFile(context, arrayOf(target.path), null, null)
                    true
                } else {
                    false
                }
            }
            ContentResolver.SCHEME_CONTENT -> {
                if (isDownloadDocument(uri) && supportsDelete(uri) && DocumentsContract.deleteDocument(context.contentResolver, uri)) {
                    true
                } else {
                    deleteMatchingDownload(archive, displayName, downloadsDir)
                }
            }
            else -> false
        }
    }.getOrDefault(false)

    private fun isDownloadDocument(uri: Uri): Boolean {
        if (!DocumentsContract.isDocumentUri(context, uri)) return false
        return when (uri.authority) {
            DOWNLOADS_AUTHORITY -> true
            EXTERNAL_STORAGE_AUTHORITY -> DocumentsContract.getDocumentId(uri)
                .startsWith(PRIMARY_DOWNLOADS_PREFIX, ignoreCase = true)
            else -> false
        }
    }

    private fun supportsDelete(uri: Uri): Boolean =
        context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use { cursor ->
            cursor.moveToFirst() && (cursor.getInt(0) and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
        } == true

    private fun deleteMatchingDownload(archive: File, displayName: String, downloadsDir: File): Boolean {
        if (displayName.isBlank() || '/' in displayName || '\\' in displayName) return false
        val candidate = File(downloadsDir, displayName)
        if (!candidate.isFile || !candidate.isInside(downloadsDir)) return false
        if (candidate.length() != archive.length() || !candidate.sameContent(archive)) return false
        if (!candidate.delete()) return false
        MediaScannerConnection.scanFile(context, arrayOf(candidate.path), null, null)
        return true
    }

    private fun File.isInside(directory: File): Boolean =
        canonicalFile.toPath().startsWith(directory.canonicalFile.toPath())

    private fun File.sameContent(other: File): Boolean = sha256().contentEquals(other.sha256())

    private fun File.sha256(): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        DigestInputStream(inputStream(), digest).use { val _ = it.transferTo(OutputStream.nullOutputStream()) }
        return digest.digest()
    }

    private companion object {
        const val ANDROID_MANIFEST = "AndroidManifest.xml"
        const val APK_SUFFIX = ".apk"
        const val MACOSX_PREFIX = "__MACOSX/"
        const val MACOSX_SEGMENT = "/__MACOSX/"
        const val APPLE_DOUBLE_PREFIX = "._"
        const val ARCHIVE_PREFIX = "bundle_"
        const val BASE_APK = "base.apk"
        const val SPLIT_PREFIX = "split_"
        const val SPLIT_CONFIG_PREFIX = "split_config."
        const val CONFIG_PREFIX = "config."
        const val MODULE_CONFIG_INFIX = ".config."
        const val MASTER_SPLIT = "master"
        const val NO_DENSITY = "nodpi"
        const val FALLBACK_LANGUAGE = "en"
        const val DOWNLOADS_AUTHORITY = "com.android.providers.downloads.documents"
        const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
        const val PRIMARY_DOWNLOADS_PREFIX = "primary:Download/"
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
        val REGION_LANGUAGE_PATTERN = Regex("[a-z]{2,3}_(?:r[a-z]{2}|[0-9]{3})")
        val ISO_LANGUAGES = ULocale.getISOLanguages().mapTo(HashSet(), String::lowercase) + setOf("in", "iw", "ji")
    }
}

private fun IOException.bundleFailure(): Failure =
    if ((cause as? ErrnoException)?.errno == OsConstants.ENOSPC) Failure.Storage else Failure.BadFile

internal fun PackageManager.installedApp(packageName: String, fallbackName: String): InstallState.Success =
    runCatching { getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)) }
        .getOrNull()
        ?.let { InstallState.Success(appLabel(packageName), updated = it.lastUpdateTime > it.firstInstallTime) }
        ?: InstallState.Success(fallbackName, updated = false)
