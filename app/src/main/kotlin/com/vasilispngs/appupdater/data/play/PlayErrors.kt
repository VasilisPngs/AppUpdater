package com.vasilispngs.appupdater.data.play

import com.aurora.gplayapi.PlayException
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.FailureException
import java.io.IOException

private const val HTTP_STATUS_MIN = 100

internal val PlayException.isUnavailable: Boolean
    get() = when (this) {
        is PlayException.AppNotPurchased,
        is PlayException.AppNotSupported,
        is PlayException.AppRemoved,
        is PlayException.NotFound,
        is PlayException.NoFilesAvailable -> true
        is PlayException.Unknown -> code in 1 until HTTP_STATUS_MIN
        else -> false
    }

internal fun Throwable.playUpdateFailure(): Failure = when (this) {
    is FailureException -> failure
    is PlayException -> if (isUnavailable) Failure.NotOffered else Failure.PlayUnavailable
    is IOException -> Failure.PlayUnreachable
    else -> Failure.NotInstalled
}

internal fun Throwable.playLookupFailure(): Failure = when (this) {
    is FailureException -> failure
    is IOException -> Failure.PlayUnreachable
    else -> Failure.PlayUnavailable
}
