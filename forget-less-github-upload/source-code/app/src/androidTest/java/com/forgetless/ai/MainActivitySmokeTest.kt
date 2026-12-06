package com.forgetless.ai

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A minimal on-device test: it actually launches the app on an emulator/phone and checks
 * real UI renders, rather than only testing logic in isolation like the JVM unit tests do.
 * Run via: Android Studio -> right-click app/src/androidTest -> Run, with a device connected.
 */
@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun completeOnboardingIfShown() {
        if (composeRule.onAllNodesWithText("FORGETLESS").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("What should we call you?").performTextInput("Test User")
            composeRule.onNodeWithText("Age").performTextInput("22")
            composeRule.onNodeWithText("Continue").performClick()

            composeRule.onNodeWithText("What do you want ForgetLess to help with?").performTextInput("Daily items")
            composeRule.onNodeWithText("Continue").performClick()

            composeRule.onNodeWithText("Start ForgetLess 🚀").performClick()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun appLaunchesOnHomeScreenWithoutCrashing() {
        completeOnboardingIfShown()
        composeRule.onAllNodesWithText("Home").onFirst().assertIsDisplayed()
    }

    @Test
    fun drawerOpensAndNavigatesToHabitsScreen() {
        completeOnboardingIfShown()
        composeRule.onNodeWithContentDescription("Menu").performClick()
        composeRule.onAllNodesWithText("Habits").onFirst().performClick()
        composeRule.onNodeWithContentDescription("Add habit").assertIsDisplayed()
    }

    @Test
    fun bottomNavOpensMoreHubScreen() {
        completeOnboardingIfShown()
        composeRule.onAllNodesWithText("More").onFirst().performClick()
        composeRule.onAllNodesWithText("Explore Workspace").onFirst().assertIsDisplayed()
    }

    @Test
    fun bottomNavOpensFocusModeScreen() {
        completeOnboardingIfShown()
        composeRule.onAllNodesWithText("Focus").onFirst().performClick()
        composeRule.onAllNodesWithText("Focus Mode").onFirst().assertIsDisplayed()
    }
}
