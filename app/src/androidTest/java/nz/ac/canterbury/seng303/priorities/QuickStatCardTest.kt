package nz.ac.canterbury.seng303.priorities

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import nz.ac.canterbury.seng303.priorities.ui.theme.PrioritiesTheme
import nz.ac.canterbury.seng303.priorities.ui.theme.ThemePreference
import nz.ac.canterbury.seng303.priorities.uiLayout.QuickStatCard
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI test for [QuickStatCard].
 *
 * Verifies that the title and value text are rendered and visible on screen.
 * Run with: ./gradlew connectedAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class QuickStatCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun quickStatCard_displaysTitleAndValue() {
        composeTestRule.setContent {
            PrioritiesTheme(themePreference = ThemePreference.LIGHT) {
                QuickStatCard(
                    title = "Total",
                    value = "42",
                    color = Color(0xFF6200EE)
                )
            }
        }

        composeTestRule.onNodeWithText("Total").assertIsDisplayed()
        composeTestRule.onNodeWithText("42").assertIsDisplayed()
    }

    @Test
    fun quickStatCard_displaysZeroValue() {
        composeTestRule.setContent {
            PrioritiesTheme(themePreference = ThemePreference.LIGHT) {
                QuickStatCard(
                    title = "Overdue",
                    value = "0",
                    color = Color.Red
                )
            }
        }

        composeTestRule.onNodeWithText("Overdue").assertIsDisplayed()
        composeTestRule.onNodeWithText("0").assertIsDisplayed()
    }

    @Test
    fun quickStatCard_displaysLargeValue() {
        composeTestRule.setContent {
            PrioritiesTheme(themePreference = ThemePreference.LIGHT) {
                QuickStatCard(
                    title = "Today",
                    value = "999",
                    color = Color.Green
                )
            }
        }

        composeTestRule.onNodeWithText("Today").assertIsDisplayed()
        composeTestRule.onNodeWithText("999").assertIsDisplayed()
    }
}
