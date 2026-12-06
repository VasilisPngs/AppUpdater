package com.vasilispngs.appupdater.data.play

import com.aurora.gplayapi.PlayException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
}
