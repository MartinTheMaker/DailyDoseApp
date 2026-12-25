package de.dailydose

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DailyDoseFlowTest {
    @get:Rule val screen = createAndroidComposeRule<MainActivity>()

    @Test fun createsPreparationDocumentsDoseAndNavigates() {
        val name = "Compose-Präparat " + System.currentTimeMillis()
        screen.waitUntil(12_000) {
            screen.onAllNodesWithText("Übersicht öffnen").fetchSemanticsNodes().isNotEmpty() ||
                screen.onAllNodesWithContentDescription("Präparat hinzufügen").fetchSemanticsNodes().isNotEmpty()
        }
        if (screen.onAllNodesWithText("Übersicht öffnen").fetchSemanticsNodes().isNotEmpty()) {
            screen.onNodeWithText("Übersicht öffnen").performClick()
        }
        screen.waitUntil(12_000) {
            screen.onAllNodesWithContentDescription("Präparat hinzufügen").fetchSemanticsNodes().isNotEmpty()
        }
        screen.onNodeWithContentDescription("Präparat hinzufügen").performClick()
        screen.onNodeWithText("Name *").performTextInput(name)
        screen.onNodeWithText("Dosierung *").performTextInput("2")
        screen.activityRule.scenario.onActivity {
            it.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(it.window.decorView.windowToken, 0)
        }
        screen.onNodeWithText("Speichern").performScrollTo().performClick()
        screen.waitUntil(12_000) { screen.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithText(name).performScrollTo().performClick()
        screen.waitUntil(12_000) {
            screen.onAllNodes(hasText(name) and isOn()).fetchSemanticsNodes().isNotEmpty()
        }
        screen.onNodeWithText("Verlauf").performClick()
        screen.onNodeWithText("Einnahmequote").performScrollTo().assertIsDisplayed()
        screen.onNodeWithText("Einstellungen").performClick()
        screen.onNodeWithText("Dunkel").performClick()
        screen.waitUntil(12_000) { screen.onAllNodes(hasText("Dunkel") and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithText("Erinnerung hinzufügen").performScrollTo().performClick()
        val reminder = "Erinnerung " + System.currentTimeMillis()
        screen.onNodeWithText("Titel *").performTextInput(reminder)
        screen.activityRule.scenario.onActivity {
            it.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(it.window.decorView.windowToken, 0)
        }
        screen.onNodeWithText("Speichern").performScrollTo().performClick()
        screen.waitUntil(12_000) { screen.onAllNodesWithText(reminder).fetchSemanticsNodes().isNotEmpty() }
    }
}
