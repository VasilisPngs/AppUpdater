package com.vasilispngs.appupdater.data.play

import com.aurora.gplayapi.PlayException
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.Delivery
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class PlayCatalogTest {
    @Test
    fun `invalidates the anonymous session only once across concurrent 401 failures`() = runTest {
        val invalidations = AtomicInteger(0)
        val retry = SessionRetry {
            delay(50)
            invalidations.incrementAndGet()
        }

        val results = (1..10).map { index ->
            async {
                var attempts = 0
                retry.execute {
                    if (attempts++ == 0 && invalidations.get() == 0) {
                        throw PlayException.Unauthorized(401, "expired")
                    }
                    index
                }
            }
        }.awaitAll()

        assertEquals((1..10).toList(), results)
        assertEquals(1, invalidations.get())
    }

    @Test
    fun `accepts only deliveries serving at least the requested version with a base APK`() {
        val base = listOf(AppFile(name = "base.apk", url = "https://example.com/base", type = AppFile.Type.BASE))
        val splitOnly = listOf(AppFile(name = "config.arm64_v8a.apk", url = "https://example.com/split", type = AppFile.Type.SPLIT))

        assertTrue(isDeliveredVersion(Delivery(files = base, versionCode = 200L), requestedVersionCode = 200L))
        assertTrue(isDeliveredVersion(Delivery(files = base, versionCode = 201L), requestedVersionCode = 200L))
        assertTrue(isDeliveredVersion(Delivery(files = base, versionCode = 0L), requestedVersionCode = 200L))
        assertFalse(isDeliveredVersion(Delivery(files = base, versionCode = 199L), requestedVersionCode = 200L))
        assertFalse(isDeliveredVersion(Delivery(files = splitOnly, versionCode = 200L), requestedVersionCode = 200L))
    }
}
