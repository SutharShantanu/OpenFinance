package com.example.domain.engine

import android.app.Application
import com.example.data.ai.AiProposedAction
import com.example.data.ai.parseAiReplyWithActions
import com.example.data.ai.parseRichPayeePicks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PayeeRuleAndAiActionsTest {

    @Test
    fun payeeRulePriorityAndStemNormalizationWork() {
        val keys = PayeeRuleEngine.keysFor(
            merchant = "UPI-981234-SWIGGY INSTAMART 482",
            notes = "Parsed from SMS • UPI ID: swiggy@okbizaxis"
        )
        assertEquals("upi:swiggy@okbizaxis", keys.first())
        assertTrue(keys.contains("stem:swiggy instamart"))
        assertEquals("zomato", PayeeRuleEngine.merchantStem("ZOMATO*ORDER912"))
        assertEquals("@okbizaxis", PayeeRuleEngine.upiHandleHint("Swiggy", "UPI ID: swiggy@okbizaxis"))
        assertTrue(PayeeRuleEngine.looksRawMerchantName("q83921@okbizaxis"))
        assertTrue(PayeeRuleEngine.looksRawMerchantName("UPI-4481-SHARMA"))
        assertFalse(PayeeRuleEngine.looksRawMerchantName("Sharma Kirana"))
    }

    @Test
    fun userRuleIsNeverOverwrittenByAiAndLegacyRulesMigrate() {
        val userRule = PayeeRule(
            key = "upi:rahul@okaxis",
            categoryId = "cat_food",
            tags = listOf("office-lunch"),
            displayName = "Rahul Canteen",
            source = PayeeRule.SOURCE_USER,
            hitCount = 2
        )
        val aiRule = PayeeRule(
            key = "upi:rahul@okaxis",
            categoryId = "cat_other",
            tags = listOf("misc"),
            source = PayeeRule.SOURCE_AI
        )
        val merged = PayeeRuleEngine.mergeRule(userRule, aiRule)
        assertEquals("cat_food", merged.categoryId)
        assertEquals(listOf("office-lunch"), merged.tags)
        assertEquals(PayeeRule.SOURCE_USER, merged.source)

        val mergedTags = PayeeRuleEngine.mergeTagsCsv("Office-Lunch,food", listOf("#office-lunch", "Tea Time"))
        assertEquals("Office-Lunch,food,tea-time", mergedTags)

        val decoded = PayeeRuleEngine.decodeRules("", legacyMap = mapOf("upi:chai@ybl" to "cat_food"))
        assertEquals("cat_food", decoded["upi:chai@ybl"]?.categoryId)
        assertTrue(decoded["upi:chai@ybl"]?.isUserRule == true)
    }

    @Test
    fun richAiPayeePicksParseObjectsAndPlainStrings() {
        val reply = """
            {"Zepto":{"categoryId":"cat_groceries","tags":["#Quick-Commerce","Home"],"displayName":"Zepto","confidence":"high"},"Chai":"cat_food","Bad":"cat_fake"}
        """.trimIndent()
        val picks = parseRichPayeePicks(reply, setOf("cat_groceries", "cat_food"))
        assertEquals(2, picks.size)
        assertEquals("cat_groceries", picks["Zepto"]?.categoryId)
        assertEquals(listOf("quick-commerce", "home"), picks["Zepto"]?.tags)
        assertEquals("high", picks["Zepto"]?.confidence)
        assertEquals("cat_food", picks["Chai"]?.categoryId)
    }

    @Test
    fun aiActionsParseAllNewFoldStyleActions() {
        val reply = """
            Done! Review these actions:
            ```openfinance-actions
            [
              {"type":"tag_transactions","merchant":"Zepto","tags":["#quick-commerce"],"month":"2026-12"},
              {"type":"rename_merchant","merchant":"UPI-4481-SHARMA","newName":"Sharma Kirana"},
              {"type":"remember_upi_rule","key":"rahul@okaxis","categoryId":"cat_food","tags":["office-lunch"],"displayName":"Rahul"},
              {"type":"split_transaction","merchant":"Dinner","splits":[{"categoryId":"cat_food","amountRupees":1200},{"categoryId":"cat_other","amountRupees":1200}]},
              {"type":"group_transactions","tag":"#trip-goa","startDate":"2026-12-12","endDate":"2026-12-16"}
            ]
            ```
        """.trimIndent()
        val parsed = parseAiReplyWithActions(reply, setOf("cat_food", "cat_other"), mapOf("cat_food" to "Food"))
        assertEquals(5, parsed.actions.size)
        assertTrue(parsed.actions[0] is AiProposedAction.TagTransactions)
        assertTrue(parsed.actions[1] is AiProposedAction.RenameMerchant)
        val rule = parsed.actions[2] as AiProposedAction.RememberUpiRule
        assertEquals("upi:rahul@okaxis", rule.key)
        assertEquals("Food", rule.categoryName)
        assertTrue(parsed.actions[3] is AiProposedAction.SplitTransaction)
        val group = parsed.actions[4] as AiProposedAction.GroupTransactions
        assertEquals("trip-goa", group.tag)
    }

    @Test
    fun transactionParserPrefersPayeeVpaWhenMultipleHandlesAppear() {
        val parsed = TransactionParserEngine.parseText(
            rawText = "Rs.250.00 debited from A/c XX1234 to rahul.sharma@okaxis via UPI Ref 123456. Alerts: alerts@hdfcbank.com",
            sourceLabel = "HDFC Bank",
            categories = emptyList()
        )
        assertNotNull(parsed)
        assertTrue(parsed!!.notes.contains("rahul.sharma@okaxis"))
        assertFalse(parsed.notes.contains("alerts@hdfcbank.com"))
    }

    @Test
    fun ownUpiIdAndEmailsAreNeverThePayee() {
        fun notes(text: String) = TransactionParserEngine.parseText(text, "HDFC Bank", emptyList())!!.notes
        val sent = notes("Rs.250.00 debited from VPA me@ybl to VPA shop@okaxis via UPI. Write to care@hdfcbank.com")
        assertTrue(sent.contains("shop@okaxis"))
        assertFalse(sent.contains("me@ybl") || sent.contains("care@"))
        val received = notes("Rs.250.00 credited to me@ybl from rahul@okaxis via UPI.")
        assertTrue(received.contains("rahul@okaxis"))
        assertFalse(received.contains("me@ybl"))
        // Rows saved by older versions may hold an e-mail address as the UPI ID.
        assertTrue(PayeeRuleEngine.extractVpas("Shop", "Parsed from SMS • UPI ID: alerts@hdfcbank.com").isEmpty())
    }

    @Test
    fun userRuleBeatsAiRuleOnAMoreSpecificKey() {
        val rules = listOf(
            PayeeRule(key = "upi:shop@ybl", categoryId = "ai", source = PayeeRule.SOURCE_AI),
            PayeeRule(key = "stem:corner shop", categoryId = "mine")
        ).associateBy { it.key }
        assertEquals("mine", PayeeRuleEngine.rulesFor("Corner Shop", "UPI ID: shop@ybl", rules).first().categoryId)
        assertEquals(listOf("work"), PayeeRuleEngine.learnableTags(listOf("#Work", "warranty")))
        assertEquals("sharma.store", PayeeRuleEngine.aiLabel("sharma.store9876543210@ybl"))
        assertEquals(null, PayeeRuleEngine.aiLabel("9876543210@ybl"))
        assertFalse(PayeeRuleEngine.matchesPayee("Zepto", "Parsed from HDFC Bank", "hdfc"))
    }

    @Test
    fun rupeeAmountsFromAiKeepTheirPaise() {
        val reply = "ok\n```openfinance-actions\n[{\"type\":\"add_expense\",\"merchant\":\"Tea\",\"categoryId\":\"c\",\"amountRupees\":19.99}]\n```"
        val action = parseAiReplyWithActions(reply, setOf("c")).actions.single() as AiProposedAction.AddExpense
        assertEquals(1999L, action.amountPaise)
    }
}
