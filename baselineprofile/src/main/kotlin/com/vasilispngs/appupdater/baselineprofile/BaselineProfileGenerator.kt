package com.vasilispngs.appupdater.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.textAsString
import androidx.test.uiautomator.uiAutomator
import org.junit.Rule
import org.junit.Test

internal const val PACKAGE_NAME = "com.vasilispngs.appupdater"

class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(packageName = PACKAGE_NAME, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
    }

    @Test
    fun screens() = rule.collect(packageName = PACKAGE_NAME) {
        pressHome()
        startActivityAndWait()
        uiAutomator {
            onElement { contentDescription?.toString() == "Settings" }.click()
            onElement { textAsString() == "Ignored apps" }.click()
            pressBack()
            onElement { textAsString() == "Theme" }.click()
            onElement { textAsString() == "OK" }.click()
            pressBack()
        }
    }
}
