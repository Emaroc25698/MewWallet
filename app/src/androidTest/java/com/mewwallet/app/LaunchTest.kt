package com.mewwallet.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

/** Run on a clean install: first start, skip onboarding, reach the dashboard, survive rotation. */
class LaunchTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun firstStartReachesDashboard() {
        rule.waitUntil(10_000) { rule.onAllNodesWithText("ข้าม").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("ข้าม").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("ยอดเงินรวมที่แอปคำนวณ").fetchSemanticsNodes().isNotEmpty() }
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("ยอดเงินรวมที่แอปคำนวณ").fetchSemanticsNodes().isNotEmpty() }
    }
}
