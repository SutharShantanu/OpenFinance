package com.example.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveSwitch
import com.example.ui.components.StitchSearchField
import com.example.ui.theme.OpenFinanceTheme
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
}
