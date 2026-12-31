package com.example.ui.screens.guide

/** Meaning of a coloured word in a guide. */
internal enum class Tone { GOOD, BAD, PLAIN }

/** One educational page. Every sentence describes what the app's own calculations do; see the engine named in [source]. */
internal class Lesson(
    val id: String, val title: String, val summary: String, val eyebrow: String, val headline: String, val body: String,
    val facts: List<Triple<String, String, Tone>>, val rules: List<Pair<String, String>>, val source: String
)

internal val LESSONS = listOf(
    Lesson(
        "networth", "Understanding net worth", "Assets minus liabilities across accounts", "NET WORTH FORMULA", "What you own minus what you owe",
        "OpenFinance adds up your balances, investments, provident fund and money lent, then subtracts card dues, loans and money borrowed.",
        listOf(Triple("+ Total assets", "Bank, cash, deposits, PF, investments, money lent", Tone.GOOD), Triple("− Total liabilities", "Cards, loans, money borrowed", Tone.BAD)),
        listOf(
            "Provident fund counts once" to "The PF page decides the figure. EPS is a pension, so it is shown but never added.",
            "Savings goals are not extra money" to "A goal only marks part of what is already in your accounts.",
            "Archived accounts are left out" to "Their history stays, but their balance no longer counts.",
            "It is always today's figure" to "Past balances are not stored; older months are worked back from your entries."
        ), "InvestmentEngine.computeNetWorthBreakdown"
    ),
    Lesson(
        "cashflow", "Understanding cash flow", "Monthly inflow versus outflow", "MONTHLY MOVEMENT", "Money coming in versus money going out",
        "Moves between your own accounts are left out, so income and spending totals stay accurate.",
        listOf(Triple("Inflow", "Salary, interest and other income", Tone.GOOD), Triple("Outflow", "Expenses, bills and loan EMIs", Tone.BAD)),
        listOf(
            "Card purchases count when you buy" to "Paying the card bill later is a transfer, so nothing is counted twice.",
            "Refunds lower spending" to "They are not income.",
            "Money lent, borrowed or settled is left out" to "It comes back or goes back. PF withdrawals are left out too.",
            "Savings rate" to "Income minus spending, as a share of income."
        ), "AccountingEngine.computeMonthlyCashFlow"
    ),
    Lesson(
        "budgets", "Understanding budgets", "Category caps and rollover rules", "SPENDING GUARDRAILS", "Gentle limits you set yourself",
        "A budget compares what you spent in a category with the monthly cap you chose. Going over never blocks anything.",
        listOf(Triple("Cycle", "Calendar month, from the 1st", Tone.PLAIN), Triple("Alerts", "From 75%, for the levels you switch on", Tone.PLAIN)),
        listOf(
            "What counts" to "Confirmed expenses in the category, less refunds. Transfers and card bill payments don't count.",
            "Split entries" to "Each part counts in its own category.",
            "Rollover" to "If you turn it on, what is left can carry into the next month.",
            "Month-end estimate" to "Spending so far, carried on at the same daily pace. It is a guess, not a promise."
        ), "BudgetEngine.evaluateBudget"
    ),
    Lesson(
        "credit", "Understanding credit utilization", "Card balance versus total card limit", "CARD RATIO", "How much of your credit limit is in use",
        "It is what you owe on the card now, billed and unbilled, divided by its credit limit. Staying under 30% is a common benchmark.",
        listOf(Triple("Under 30%", "Comfortable headroom", Tone.GOOD), Triple("Above 30%", "Paying part early lowers it", Tone.BAD)),
        listOf(
            "Statement and unbilled" to "Purchases after the last statement count at once, before they appear on a bill.",
            "Payments" to "They clear the last statement first, then newer purchases.",
            "OpenFinance has no credit score" to "It never contacts a credit bureau. This is only your own ratio."
        ), "AccountingEngine.computeCreditCardSummary"
    ),
    Lesson(
        "insights", "Understanding financial insights", "Trends and ratios worked out on this phone", "ON-DEVICE ANALYTICS", "Plain arithmetic, done locally",
        "Savings rate, projections and category trends are worked out on your phone from your own entries.",
        listOf(Triple("Worked out here", "No analytics servers", Tone.GOOD), Triple("Needs history", "Unusual spending needs two earlier months", Tone.PLAIN)),
        listOf(
            "Unusual spending" to "A category or payee at least 1.5 times its recent average, and ₹1,000 or more above it.",
            "Missing data is said plainly" to "With too little history you see that, not an invented score.",
            "The AI assistant is separate" to "It is off until you add your own key. Then your questions, with the data you allow, go to that provider."
        ), "FinancialIntelligenceEngine.buildSnapshot"
    )
)

/** Short definitions, in the words the app uses on screen. */
internal val TERMS = listOf(
    "Transfer" to "Money moved between your own accounts. Neither income nor spending.",
    "Statement balance" to "What the last card bill asked for. Unbilled spending comes on top.",
    "EMI" to "One loan instalment. Only its principal part lowers what you owe; the rest is interest.",
    "Take-home pay" to "Salary after deductions, as credited to your bank.",
    "EPF" to "Provident fund: your share and your employer's. Both belong to you and count in net worth.",
    "EPS" to "The pension part of your employer's share. Listed separately and never counted as savings.",
    "Financial year" to "April to March, as used in India.",
    "Savings goal" to "A target you set aside in thought. The money stays in your account.",
    "Backup" to "An encrypted .ofbak file with everything, for bringing your data back.",
    "Export" to "A readable CSV, JSON or PDF file. Not encrypted, and not a backup."
)
