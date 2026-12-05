package com.forgetless.ai

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A minimal on-device test: it actually launches the app on an emulator/phone and checks
 * real UI renders, rather than only testing logic in isolation like the JVM unit tests do.
 * Run via: Android Studio -> right-click app/src/androidTest -> Run, with a device connected.
 *
 * Uses onAllNodesWithText(...).onFirst() instead of onNodeWithText(...) because the nav
 * drawer's labels stay in the semantics tree even while closed, so a label that also
 * appears in the top bar (like "Home" or "Habits") can otherwise match twice and fail
 * the test on a false ambiguity rather than a real bug.
 */
@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appLaunchesOnHomeScreenWithoutCrashing() {
        // If startup crashed, no node with this text would exist at all.
        composeRule.onAllNodesWithText("Home").onFirst().assertIsDisplayed()
    }

    @Test
    fun drawerOpensAndNavigatesToHabitsScreen() {
        composeRule.onNodeWithContentDescription("Menu").performClick()
        composeRule.onAllNodesWithText("Habits").onFirst().performClick()
        // The Habits screen's "+" button is unique to that screen, so finding it
        // confirms navigation actually happened rather than just a label existing somewhere.
        composeRule.onNodeWithContentDescription("Add habit").assertIsDisplayed()
    }
}
