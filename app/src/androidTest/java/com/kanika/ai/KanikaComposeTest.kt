package com.kanika.ai

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class KanikaComposeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomNavigationSwitchesBetweenAllModules() {
        composeRule.onNodeWithText("KANIKA").assertIsDisplayed()

        composeRule.onNodeWithText("Markets").performClick()
        composeRule.onNodeWithText("Stock Analyzer Pro").assertIsDisplayed()

        composeRule.onNodeWithText("Paper & Risk").performClick()
        composeRule.onNodeWithText("Paper Trading & Risk").assertIsDisplayed()

        composeRule.onNodeWithText("Backtest").performClick()
        composeRule.onNodeWithText("Strategy Backtester").assertIsDisplayed()

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Settings & Security").assertIsDisplayed()
    }
}
