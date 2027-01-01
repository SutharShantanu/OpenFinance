package com.example.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveSwitch
import com.example.ui.components.StitchFormField
import com.example.ui.components.StitchSearchField
import com.example.ui.theme.OpenFinanceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SpokenNamesTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun `a switch in a row and a search field say what they are`() {
        rule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    ExpressiveSegmentedItem(index = 0, count = 1, headline = "EMI due", trailing = { ExpressiveSwitch(true, {}) })
                    StitchSearchField("", {}, "Search settings")
                }
            }
        }
        rule.onNode(isToggleable() and hasContentDescription("EMI due")).assertIsOn()
        rule.onNode(hasSetTextAction() and hasContentDescription("Search settings")).assertExists()
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test
    fun `Tab leaves a field with several lines`() {
        var notes = ""
        rule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    StitchFormField("Notes", notes, { notes = it }, singleLine = false, testTag = "notes")
                    StitchFormField("Next", "", {}, testTag = "next")
                }
            }
        }
        rule.onNodeWithTag("notes").performClick().performKeyInput { pressKey(Key.Tab) }
        rule.onNodeWithTag("next").assertIsFocused()
        assertEquals("", notes)
    }
}
