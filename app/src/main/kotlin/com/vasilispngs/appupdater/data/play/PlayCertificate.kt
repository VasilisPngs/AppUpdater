package com.vasilispngs.appupdater.data.play

import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import java.security.MessageDigest
import java.util.Base64

internal fun PackageManager.playCertificateHash(packageName: String): String? = runCatching {
    val signingInfo = getPackageInfo(
        packageName,
        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
    ).signingInfo ?: return null
    val signer = signingInfo.history().lastOrNull() ?: return null
    val digest = MessageDigest.getInstance("SHA-1").digest(signer.toByteArray())
    Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
}.getOrNull()

internal fun SigningInfo.history(): List<Signature> =
    (if (hasMultipleSigners()) apkContentsSigners else signingCertificateHistory)?.asList().orEmpty()
