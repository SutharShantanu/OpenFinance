package com.example

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.network.SplitupBalance
import com.example.data.network.SplitupMoney
import com.example.data.network.SplitupSnapshot
import com.example.ui.screens.settings.SplitupCard
import com.example.ui.screens.settings.SplitupUiState
import com.example.ui.theme.OpenFinanceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h1100dp-xhdpi", application = Application::class)
class SplitupCardTest {
    @get:Rule
    val compose = createComposeRule()

    private fun inr(paise: Long) = listOf(SplitupMoney("INR", paise, ""))

    @Test
    fun tabsSplitBalancesByDirectionAndDisconnectAsksFirst() {
        var disconnected = 0
        val data = SplitupSnapshot(
            owedToYou = inr(880_890), youOwe = inr(477_670),
            people = listOf(SplitupBalance("Asha", inr(531_994)), SplitupBalance("Ravi", inr(-392_830)), SplitupBalance("Meera", inr(348_896)), SplitupBalance("Kabir", inr(-84_840)), SplitupBalance("Zoya", emptyList())),
            groups = listOf(SplitupBalance("Trip", inr(-265_050)))
        )
        compose.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                androidx.compose.material3.Surface {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                        SplitupCard(SplitupUiState(data = data), true, false, System.currentTimeMillis(), {}, {}, { disconnected++ })
                    }
                }
            }
        }
        compose.onNodeWithText("Owe you (2)").assertIsDisplayed()
        compose.onNodeWithText("You owe (2)").assertIsDisplayed()
        compose.onNodeWithText("Overall, you get back ₹4,032.20").assertIsDisplayed()
        compose.onNodeWithTag("splitup_tab_groups").performClick()
        compose.onNodeWithText("Trip").assertIsDisplayed()
        compose.onNodeWithText("Asha").assertDoesNotExist()
        compose.onNodeWithContentDescription("Disconnect Splitup").performClick()
        assertEquals(0, disconnected)
        compose.onNodeWithText("Disconnect").performClick()
        assertEquals(1, disconnected)
    }
}
