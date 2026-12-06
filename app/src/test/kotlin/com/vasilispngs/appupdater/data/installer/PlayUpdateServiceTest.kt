package com.vasilispngs.appupdater.data.installer

import org.junit.Assert.assertTrue
import org.junit.Test

class PlayUpdateServiceTest {
    @Test
    fun `computes safe positive job IDs away from static notification IDs`() {
        val samples = listOf("", "com.example.app", "polygenelubricants", "com.android.chrome")
        samples.forEach { packageName ->
            val id = PlayUpdateService.jobId(packageName)
            assertTrue("Expected safe jobId >= 1000 for $packageName but got $id", id >= 1_000)
        }
    }
}
