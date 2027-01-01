package com.example.ui.screens.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.util.MoneyFormatter
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchSectionHeader
import com.example.ui.screens.data.Lead
import com.example.ui.screens.data.MainButton
import com.example.ui.screens.data.QuietButton
import com.example.ui.screens.guide.SetupStep
import com.example.ui.screens.guide.StepRow
import com.example.ui.screens.salary.LinkRow

/** Home before there is any record: honest zero, and the ways to begin. */
@Composable
internal fun FirstRunHome(notices: HomeNotices, masked: Boolean, onGuide: (String) -> Unit, onData: (String) -> Unit, onSample: () -> Unit, onMessages: () -> Unit) = Column(Modifier.testTag("home_first_run")) {
    Lead("Total net worth", MoneyFormatter.formatPaise(0, masked, includeDecimalWhenWhole = true), "No accounts or entries yet. Add an account or log an entry to begin.")
    StitchSectionHeader("Getting started", modifier = Modifier.padding(top = 16.dp), actionLabel = "View checklist", onActionClick = { onGuide("checklist") })
    StitchHairline()
    listOf(SetupStep.ACCOUNT, SetupStep.ENTRY, SetupStep.BUDGET).forEach { step -> StepRow(step, false) { onGuide(step.page) } }
    if (BuildConfig.DIRECT) LinkRow("Find accounts in bank messages", "Reads bank SMS on this phone, if you allow it", "home_from_messages", onMessages)
    LinkRow("Explore sample data", "Look around with made-up records. Remove them later in Settings", "home_sample", onSample)
    MainButton("Finish optional setup", "home_setup") { onGuide("setup") }
    QuietButton("Import a backup or CSV", "home_import") { onGuide("start") }
}
