package com.vasilispngs.appupdater.data.installer

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings
import com.vasilispngs.appupdater.R
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class PackageFile(
    val name: String,
    val uri: Uri,
    val size: Long,
    val modifiedAt: Long,
    val location: String
)

class PackageFiles(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    val storageChanges: Flow<Unit> = callbackFlow {
        val storage = context.getSystemService(StorageManager::class.java)
        val callback = object : StorageManager.StorageVolumeCallback() {
            override fun onStateChanged(volume: StorageVolume) {
                val _ = trySend(Unit)
            }
        }
        storage.registerStorageVolumeCallback(context.mainExecutor, callback)
        awaitClose { storage.unregisterStorageVolumeCallback(callback) }
    }.conflate()

    suspend fun list(): List<PackageFile> = withContext(ioDispatcher) {
        val found = mutableListOf<PackageFile>()
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        found += scan(downloads, context.getString(R.string.downloads), SUBFOLDER_DEPTH)
        val internal = Environment.getExternalStorageDirectory()
        found += scan(File(internal, DOWNLOADER_DIR), DOWNLOADER_DIR, SUBFOLDER_DEPTH)
        found += scan(internal, context.getString(R.string.internal_storage), ROOT_DEPTH)
        val storage = context.getSystemService(StorageManager::class.java)
        storage.storageVolumes.forEach { volume ->
            if (volume.isRemovable && (volume.state == Environment.MEDIA_MOUNTED || volume.state == Environment.MEDIA_MOUNTED_READ_ONLY)) {
                volume.directory?.takeIf(File::canRead)?.let { found += scan(it, volume.getDescription(context), SUBFOLDER_DEPTH) }
            }
        }
        found.distinctBy { it.uri }
            .sortedWith(compareByDescending(PackageFile::modifiedAt).thenBy { it.name.lowercase(Locale.ROOT) })
    }

    private fun scan(root: File, location: String, maxDepth: Int): List<PackageFile> {
        if (!root.isDirectory) return emptyList()
        val found = mutableListOf<PackageFile>()
        fun collect(directory: File, depth: Int) {
            directory.listFiles()?.forEach { file ->
                if (file.isHidden) return@forEach
                when {
                    file.isFile && isPackageFile(file.name) -> found += PackageFile(
                        name = file.name,
                        uri = Uri.fromFile(file),
                        size = file.length(),
                        modifiedAt = file.lastModified(),
                        location = location
                    )
                    file.isDirectory && depth < maxDepth -> collect(file, depth + 1)
                }
            }
        }
        collect(root, 1)
        return found
    }

    private companion object {
        const val DOWNLOADER_DIR = "Downloader"
        const val ROOT_DEPTH = 1
        const val SUBFOLDER_DEPTH = 2
    }
}

private val PACKAGE_EXTENSIONS = setOf("apk", "apkm", "apks", "xapk")

internal fun isPackageFile(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase(Locale.ROOT) in PACKAGE_EXTENSIONS

internal fun Context.hasSystemFilePicker(): Boolean {
    if (packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return false
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
    val resolved = packageManager.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        ?: return false
    return !resolved.activityInfo.packageName.contains("stub", ignoreCase = true)
}

internal fun Context.allFilesSettings(): Intent? =
    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", packageName, null))
        .takeIf { packageManager.resolveActivity(it, PackageManager.ResolveInfoFlags.of(0)) != null }
