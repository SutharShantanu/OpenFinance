package com.example.data.repository

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryAccountingRole
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CategoryType
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.GoalCategory
import com.example.data.local.entity.GoalContributionEntity
import com.example.data.local.entity.InterestRateType
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import java.util.Calendar

object DemoDataSeeder {

    fun defaultCategories(): List<CategoryEntity> = listOf(
        // Expense Categories (preserving all 9 legacy cat_* IDs)
        CategoryEntity(id = "cat_food", name = "Food & Dining", type = CategoryType.EXPENSE.name, iconName = "restaurant", colorHex = 0xFFE65100, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 1),
        CategoryEntity(id = "cat_groceries", name = "Groceries", type = CategoryType.EXPENSE.name, iconName = "shopping_basket", colorHex = 0xFF2E7D32, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 2),
        CategoryEntity(id = "cat_transport", name = "Transport & Fuel", type = CategoryType.EXPENSE.name, iconName = "directions_car", colorHex = 0xFF0277BD, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 3),
        CategoryEntity(id = "cat_housing", name = "Rent & Housing", type = CategoryType.EXPENSE.name, iconName = "home", colorHex = 0xFF6A1B9A, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 4),
        CategoryEntity(id = "cat_bills", name = "Bills & Utilities", type = CategoryType.EXPENSE.name, iconName = "receipt_long", colorHex = 0xFF00838F, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 5),
        CategoryEntity(id = "cat_shopping", name = "Shopping", type = CategoryType.EXPENSE.name, iconName = "shopping_bag", colorHex = 0xFFC2185B, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 6),
        CategoryEntity(id = "cat_health", name = "Health & Medical", type = CategoryType.EXPENSE.name, iconName = "medical_services", colorHex = 0xFFD32F2F, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 7),
        // Personal loans between people: transfers, not spending or income.
        CategoryEntity(id = "cat_lent", name = "Money Lent", type = CategoryType.EXPENSE.name, iconName = "volunteer_activism", colorHex = 0xFF00897B, isDefault = true, accountingRole = CategoryAccountingRole.TRANSFER.name, sortOrder = 30),
        CategoryEntity(id = "cat_borrowed", name = "Money Borrowed", type = CategoryType.EXPENSE.name, iconName = "handshake", colorHex = 0xFF8D6E63, isDefault = true, accountingRole = CategoryAccountingRole.TRANSFER.name, sortOrder = 31),
        CategoryEntity(id = "cat_settlement", name = "Settlement", type = CategoryType.EXPENSE.name, iconName = "task_alt", colorHex = 0xFF5C6BC0, isDefault = true, accountingRole = CategoryAccountingRole.TRANSFER.name, sortOrder = 32),
        // Own savings coming back, not income.
        CategoryEntity(id = "cat_pf", name = "PF Withdrawal", type = CategoryType.INCOME.name, iconName = "savings", colorHex = 0xFF2E7D32, isDefault = true, accountingRole = CategoryAccountingRole.TRANSFER.name, sortOrder = 33),
        CategoryEntity(id = "cat_emi", name = "Loan & EMI", type = CategoryType.EXPENSE.name, iconName = "account_balance", colorHex = 0xFF455A64, isDefault = true, accountingRole = CategoryAccountingRole.DEBT_SERVICE.name, sortOrder = 8),
        CategoryEntity(id = "cat_entertainment", name = "Entertainment", type = CategoryType.EXPENSE.name, iconName = "movie", colorHex = 0xFFEF6C00, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 9),
        CategoryEntity(id = "cat_education", name = "Education", type = CategoryType.EXPENSE.name, iconName = "school", colorHex = 0xFF283593, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 10),
        CategoryEntity(id = "cat_travel", name = "Travel", type = CategoryType.EXPENSE.name, iconName = "flight", colorHex = 0xFF00796B, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 11),
        CategoryEntity(id = "cat_insurance", name = "Insurance", type = CategoryType.EXPENSE.name, iconName = "shield", colorHex = 0xFF37474F, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 12),
        CategoryEntity(id = "cat_personal_care", name = "Personal Care", type = CategoryType.EXPENSE.name, iconName = "spa", colorHex = 0xFFAD1457, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 13),
        CategoryEntity(id = "cat_charges", name = "Financial Charges & Tax", type = CategoryType.EXPENSE.name, iconName = "receipt_long", colorHex = 0xFF5D4037, isDefault = true, accountingRole = CategoryAccountingRole.EXPENSE.name, sortOrder = 14),
        CategoryEntity(id = "cat_investment", name = "SIP & Investments", type = CategoryType.EXPENSE.name, iconName = "trending_up", colorHex = 0xFF1565C0, isDefault = true, accountingRole = CategoryAccountingRole.INVESTMENT.name, sortOrder = 15),

        // Income Categories (preserving all 3 legacy cat_* IDs)
        CategoryEntity(id = "cat_salary", name = "Salary", type = CategoryType.INCOME.name, iconName = "payments", colorHex = 0xFF0D7377, isDefault = true, accountingRole = CategoryAccountingRole.INCOME.name, sortOrder = 1),
        CategoryEntity(id = "cat_freelance", name = "Bonus & Side Income", type = CategoryType.INCOME.name, iconName = "trending_up", colorHex = 0xFF1B5E20, isDefault = true, accountingRole = CategoryAccountingRole.INCOME.name, sortOrder = 2),
        CategoryEntity(id = "cat_interest", name = "Interest & Dividends", type = CategoryType.INCOME.name, iconName = "account_balance", colorHex = 0xFF006064, isDefault = true, accountingRole = CategoryAccountingRole.INCOME.name, sortOrder = 3),
        CategoryEntity(id = "cat_gifts", name = "Gifts & Family", type = CategoryType.INCOME.name, iconName = "card_giftcard", colorHex = 0xFF7B1FA2, isDefault = true, accountingRole = CategoryAccountingRole.INCOME.name, sortOrder = 4),
        CategoryEntity(id = "cat_other_income", name = "Other Income", type = CategoryType.INCOME.name, iconName = "payments", colorHex = 0xFF546E73, isDefault = true, accountingRole = CategoryAccountingRole.INCOME.name),
        CategoryEntity(id = "cat_refund", name = "Refunds & Cashback", type = CategoryType.INCOME.name, iconName = "replay", colorHex = 0xFF00695C, isDefault = true, accountingRole = CategoryAccountingRole.INCOME.name, sortOrder = 5)
    )

    data class DemoDataset(
        val accounts: List<AccountEntity>,
        val transactions: List<TransactionEntity>,
        val creditCards: List<CreditCardEntity>,
        val loans: List<LoanEntity>,
        val salaries: List<SalaryRecordEntity>,
        val budgets: List<BudgetEntity>,
        val goals: List<SavingsGoalEntity>,
        val goalContributions: List<GoalContributionEntity>,
        val recurringPayments: List<RecurringPaymentEntity>,
        val detections: List<DetectionRecordEntity>
    )

    fun createRealisticIndianDemo(nowMillis: Long = System.currentTimeMillis()): DemoDataset {
        val monthKey = DateUtils.currentMonthKey(nowMillis)
        val prevMonthKey = DateUtils.shiftMonthKey(monthKey, -1)
        val twoMonthsAgoKey = DateUtils.shiftMonthKey(monthKey, -2)

        fun dayMillis(targetMonthKey: String, day: Int, hour: Int = 11): Long {
            val (start, end) = DateUtils.monthBounds(targetMonthKey)
            val cal = Calendar.getInstance().apply {
                timeInMillis = start
                val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, day.coerceIn(1, maxDay))
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 15)
            }
            return cal.timeInMillis.coerceIn(start, end)
        }

        val hdfcId = "demo_acct_hdfc"
        val sbiId = "demo_acct_sbi"
        val cashId = "demo_acct_cash"
        val upiLiteId = "demo_acct_upilite"

        val accounts = listOf(
            AccountEntity(
                id = hdfcId,
                name = "HDFC Salary Savings",
                type = AccountType.SAVINGS.name,
                institution = "HDFC Bank",
                lastFourDigits = "4821",
                openingBalancePaise = 1_85_000_00L, // ₹1,85,000
                balanceProvenance = BalanceProvenance.CALCULATED.name,
                isDemoData = true
            ),
            AccountEntity(
                id = sbiId,
                name = "SBI Reserve Savings",
                type = AccountType.SAVINGS.name,
                institution = "State Bank of India",
                lastFourDigits = "9104",
                openingBalancePaise = 3_40_000_00L, // ₹3,40,000
                balanceProvenance = BalanceProvenance.CALCULATED.name,
                isDemoData = true
            ),
            AccountEntity(
                id = upiLiteId,
                name = "UPI Lite Wallet",
                type = AccountType.DIGITAL_WALLET.name,
                institution = "NPCI UPI Lite",
                openingBalancePaise = 2_500_00L,
                balanceProvenance = BalanceProvenance.CALCULATED.name,
                isDemoData = true
            ),
            AccountEntity(
                id = cashId,
                name = "Cash Wallet",
                type = AccountType.CASH.name,
                institution = "Physical Cash",
                openingBalancePaise = 4_800_00L,
                balanceProvenance = BalanceProvenance.MANUAL.name,
                isDemoData = true
            )
        )

        val hdfcCardId = "demo_cc_hdfc"
        val iciciCardId = "demo_cc_icici"

        val creditCards = listOf(
            CreditCardEntity(
                id = hdfcCardId,
                bankName = "HDFC Bank",
                nickname = "Millennia Visa",
                lastFourDigits = "7732",
                creditLimitPaise = 3_00_000_00L,
                billingDayOfMonth = 15,
                dueDayOfMonth = 5,
                statementBalancePaise = 18_450_00L,
                minimumDuePaise = 925_00L,
                isDemoData = true
            ),
            CreditCardEntity(
                id = iciciCardId,
                bankName = "ICICI Bank",
                nickname = "Amazon Pay Visa",
                lastFourDigits = "2091",
                creditLimitPaise = 2_00_000_00L,
                billingDayOfMonth = 20,
                dueDayOfMonth = 10,
                statementBalancePaise = 6_200_00L,
                minimumDuePaise = 310_00L,
                isDemoData = true
            )
        )

        val transactions = listOf(
            // Current month income
            TransactionEntity(
                id = "demo_tx_sal_cur",
                amountPaise = 1_12_500_00L,
                type = TransactionType.INCOME.name,
                timestampMillis = dayMillis(monthKey, 1, 10),
                accountId = hdfcId,
                categoryId = "cat_salary",
                merchant = "TechCorp India Pvt Ltd",
                description = "Monthly Net Salary",
                paymentMethod = PaymentMethod.NET_BANKING.name,
                source = TransactionSource.MANUAL.name,
                status = TransactionStatus.CONFIRMED.name,
                isDemoData = true
            ),
            // Current month expenses
            TransactionEntity(
                id = "demo_tx_rent_cur",
                amountPaise = 24_000_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(monthKey, 3, 9),
                accountId = hdfcId,
                categoryId = "cat_housing",
                merchant = "Prestige Residency",
                description = "Monthly House Rent",
                paymentMethod = PaymentMethod.UPI.name,
                source = TransactionSource.MANUAL.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_emi_cur",
                amountPaise = 16_840_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(monthKey, 5, 8),
                accountId = hdfcId,
                categoryId = "cat_emi",
                merchant = "HDFC Auto Finance",
                description = "Car Loan EMI #18",
                paymentMethod = PaymentMethod.AUTO_DEBIT.name,
                source = TransactionSource.MANUAL.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_groc_cur",
                amountPaise = 3_420_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(monthKey, 6, 19),
                accountId = hdfcId,
                categoryId = "cat_groceries",
                merchant = "Blinkit",
                description = "Weekly groceries & staples",
                paymentMethod = PaymentMethod.UPI.name,
                source = TransactionSource.NOTIFICATION.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_food_cur",
                amountPaise = 1_280_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(monthKey, 8, 21),
                creditCardId = hdfcCardId,
                categoryId = "cat_food",
                merchant = "Swiggy Dineout",
                description = "Weekend dinner",
                paymentMethod = PaymentMethod.CARD.name,
                source = TransactionSource.NOTIFICATION.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_bill_cur",
                amountPaise = 2_199_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(monthKey, 10, 14),
                creditCardId = iciciCardId,
                categoryId = "cat_bills",
                merchant = "Airtel Fiber + Mobile",
                description = "Broadband & postpaid",
                paymentMethod = PaymentMethod.CARD.name,
                source = TransactionSource.MANUAL.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_shop_cur",
                amountPaise = 4_999_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(monthKey, 11, 16),
                creditCardId = iciciCardId,
                categoryId = "cat_shopping",
                merchant = "Amazon India",
                description = "Wireless headphones",
                paymentMethod = PaymentMethod.CARD.name,
                source = TransactionSource.NOTIFICATION.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_refund_cur",
                amountPaise = 750_00L,
                type = TransactionType.REFUND.name,
                timestampMillis = dayMillis(monthKey, 12, 12),
                creditCardId = iciciCardId,
                categoryId = "cat_refund",
                merchant = "Amazon India",
                description = "Accessory return refund",
                paymentMethod = PaymentMethod.CARD.name,
                linkedTransactionId = "demo_tx_shop_cur",
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_fuel_cur",
                amountPaise = 2_400_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(monthKey, 14, 18),
                accountId = hdfcId,
                categoryId = "cat_transport",
                merchant = "Shell Petrol Pump",
                description = "Full tank petrol",
                paymentMethod = PaymentMethod.UPI.name,
                isDemoData = true
            ),
            // Internal transfer (excluded from income/expense)
            TransactionEntity(
                id = "demo_tx_xfer_cur",
                amountPaise = 25_000_00L,
                type = TransactionType.TRANSFER.name,
                timestampMillis = dayMillis(monthKey, 4, 12),
                accountId = hdfcId,
                destinationAccountId = sbiId,
                merchant = "Self Transfer",
                description = "Monthly reserve savings transfer",
                paymentMethod = PaymentMethod.NET_BANKING.name,
                isDemoData = true
            ),
            // Previous month transactions for charts & comparison
            TransactionEntity(
                id = "demo_tx_sal_prev",
                amountPaise = 1_12_500_00L,
                type = TransactionType.INCOME.name,
                timestampMillis = dayMillis(prevMonthKey, 1, 10),
                accountId = hdfcId,
                categoryId = "cat_salary",
                merchant = "TechCorp India Pvt Ltd",
                description = "Monthly Net Salary",
                paymentMethod = PaymentMethod.NET_BANKING.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_rent_prev",
                amountPaise = 24_000_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(prevMonthKey, 3, 9),
                accountId = hdfcId,
                categoryId = "cat_housing",
                merchant = "Prestige Residency",
                description = "Monthly House Rent",
                paymentMethod = PaymentMethod.UPI.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_emi_prev",
                amountPaise = 16_840_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(prevMonthKey, 5, 8),
                accountId = hdfcId,
                categoryId = "cat_emi",
                merchant = "HDFC Auto Finance",
                description = "Car Loan EMI #17",
                paymentMethod = PaymentMethod.AUTO_DEBIT.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_misc_prev",
                amountPaise = 18_500_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(prevMonthKey, 18, 17),
                creditCardId = hdfcCardId,
                categoryId = "cat_food",
                merchant = "Dining & Travel",
                description = "Monthly card expenses",
                paymentMethod = PaymentMethod.CARD.name,
                isDemoData = true
            ),
            // Two months ago
            TransactionEntity(
                id = "demo_tx_sal_2",
                amountPaise = 1_06_000_00L,
                type = TransactionType.INCOME.name,
                timestampMillis = dayMillis(twoMonthsAgoKey, 1, 10),
                accountId = hdfcId,
                categoryId = "cat_salary",
                merchant = "TechCorp India Pvt Ltd",
                description = "Monthly Net Salary",
                paymentMethod = PaymentMethod.NET_BANKING.name,
                isDemoData = true
            ),
            TransactionEntity(
                id = "demo_tx_exp_2",
                amountPaise = 56_200_00L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = dayMillis(twoMonthsAgoKey, 12, 15),
                accountId = hdfcId,
                categoryId = "cat_bills",
                merchant = "Combined Living Expenses",
                description = "Rent, EMI & Utilities",
                paymentMethod = PaymentMethod.UPI.name,
                isDemoData = true
            )
        )

        val loans = listOf(
            LoanEntity(
                id = "demo_loan_car",
                name = "Honda City Car Loan",
                lender = "HDFC Auto Finance",
                loanType = LoanType.VEHICLE.name,
                originalPrincipalPaise = 7_50_000_00L,
                verifiedOutstandingPaise = null,
                interestRateBps = 890, // 8.90%
                rateType = InterestRateType.FIXED.name,
                emiAmountPaise = 16_840_00L,
                startDateMillis = DateUtils.addMonths(nowMillis, -18),
                tenureMonths = 60,
                paidInstallments = 18,
                paymentDayOfMonth = 5,
                linkedAccountId = hdfcId,
                isDemoData = true
            ),
            LoanEntity(
                id = "demo_loan_edu",
                name = "Postgrad Education Loan",
                lender = "SBI Education",
                loanType = LoanType.EDUCATION.name,
                originalPrincipalPaise = 4_00_000_00L,
                verifiedOutstandingPaise = 1_92_000_00L,
                interestRateBps = 845, // 8.45%
                rateType = InterestRateType.VARIABLE.name,
                emiAmountPaise = 10_400_00L,
                startDateMillis = DateUtils.addMonths(nowMillis, -26),
                tenureMonths = 48,
                paidInstallments = 26,
                paymentDayOfMonth = 12,
                linkedAccountId = sbiId,
                isDemoData = true
            )
        )

        val salaries = listOf(
            SalaryRecordEntity(
                id = "demo_sal_2026",
                employerName = "TechCorp India Pvt Ltd",
                designation = "Senior Software Engineer",
                effectiveDateMillis = DateUtils.addMonths(nowMillis, -4),
                monthlyGrossPaise = 1_36_000_00L,
                fixedCompensationPaise = 14_80_000_00L,
                variableCompensationPaise = 1_52_000_00L,
                annualCtcPaise = 16_32_000_00L,
                actualInHandPaise = 1_12_500_00L,
                deductionsPaise = 14_500_00L,
                pfContributionPaise = 9_000_00L,
                incrementPercentBps = 1500,
                notes = "FY26 Annual Appraisal",
                isDemoData = true
            ),
            SalaryRecordEntity(
                id = "demo_sal_2025",
                employerName = "TechCorp India Pvt Ltd",
                designation = "Software Engineer II",
                effectiveDateMillis = DateUtils.addMonths(nowMillis, -16),
                monthlyGrossPaise = 1_18_000_00L,
                fixedCompensationPaise = 12_90_000_00L,
                variableCompensationPaise = 1_29_000_00L,
                annualCtcPaise = 14_19_000_00L,
                actualInHandPaise = 99_400_00L,
                deductionsPaise = 11_100_00L,
                pfContributionPaise = 7_500_00L,
                incrementPercentBps = 1200,
                notes = "FY25 Promotion",
                isDemoData = true
            )
        )

        val budgets = listOf(
            BudgetEntity(
                id = "demo_bud_food",
                name = "Food & Dining",
                categoryId = "cat_food",
                monthKey = monthKey,
                limitPaise = 8_000_00L,
                isDemoData = true
            ),
            BudgetEntity(
                id = "demo_bud_groc",
                name = "Groceries",
                categoryId = "cat_groceries",
                monthKey = monthKey,
                limitPaise = 7_500_00L,
                isDemoData = true
            ),
            BudgetEntity(
                id = "demo_bud_shop",
                name = "Shopping",
                categoryId = "cat_shopping",
                monthKey = monthKey,
                limitPaise = 6_000_00L,
                rolloverEnabled = true,
                rolloverCarriedPaise = 1_200_00L,
                isDemoData = true
            ),
            BudgetEntity(
                id = "demo_bud_trans",
                name = "Transport & Fuel",
                categoryId = "cat_transport",
                monthKey = monthKey,
                limitPaise = 5_000_00L,
                isDemoData = true
            )
        )

        val goals = listOf(
            SavingsGoalEntity(
                id = "demo_goal_emerg",
                name = "6-Month Emergency Fund",
                category = GoalCategory.EMERGENCY_FUND.name,
                targetAmountPaise = 4_50_000_00L,
                savedAmountPaise = 3_40_000_00L,
                deadlineMillis = DateUtils.addMonths(nowMillis, 6),
                notes = "Parked in SBI Reserve Savings",
                isDemoData = true
            ),
            SavingsGoalEntity(
                id = "demo_goal_trip",
                name = "Ladakh Bike Trip",
                category = GoalCategory.TRAVEL.name,
                targetAmountPaise = 85_000_00L,
                savedAmountPaise = 48_000_00L,
                deadlineMillis = DateUtils.addMonths(nowMillis, 4),
                notes = "Summer travel fund",
                isDemoData = true
            )
        )

        val goalContributions = listOf(
            GoalContributionEntity(
                id = "demo_contrib_1",
                goalId = "demo_goal_trip",
                amountPaise = 12_000_00L,
                timestampMillis = dayMillis(monthKey, 5, 11),
                accountId = hdfcId,
                notes = "Monthly trip allocation",
                isDemoData = true
            )
        )

        val recurring = listOf(
            RecurringPaymentEntity(
                id = "demo_rec_rent",
                title = "House Rent",
                type = TransactionType.EXPENSE.name,
                amountPaise = 24_000_00L,
                frequency = RecurrenceFrequency.MONTHLY.name,
                nextDueDateMillis = DateUtils.nextOccurrenceForDayOfMonth(3, nowMillis),
                accountId = hdfcId,
                categoryId = "cat_housing",
                isConfirmed = true,
                isDemoData = true
            ),
            RecurringPaymentEntity(
                id = "demo_rec_wifi",
                title = "Airtel Xstream Fiber",
                type = TransactionType.EXPENSE.name,
                amountPaise = 1_179_00L,
                frequency = RecurrenceFrequency.MONTHLY.name,
                nextDueDateMillis = DateUtils.nextOccurrenceForDayOfMonth(18, nowMillis),
                accountId = hdfcId,
                categoryId = "cat_bills",
                isConfirmed = true,
                isDemoData = true
            ),
            RecurringPaymentEntity(
                id = "demo_rec_ott",
                title = "Netflix & Spotify",
                type = TransactionType.EXPENSE.name,
                amountPaise = 768_00L,
                frequency = RecurrenceFrequency.MONTHLY.name,
                nextDueDateMillis = DateUtils.nextOccurrenceForDayOfMonth(22, nowMillis),
                accountId = hdfcId,
                categoryId = "cat_entertainment",
                isConfirmed = false, // Suggested recurring payment awaiting user confirmation!
                isDemoData = true
            )
        )

        val detections = listOf(
            DetectionRecordEntity(
                id = "demo_det_1",
                rawSource = TransactionSource.NOTIFICATION.name,
                sourceLabel = "Google Pay (GPay)",
                amountPaise = 445_00L,
                direction = DetectionDirection.DEBIT.name,
                merchant = "Zomato Order",
                accountHint = "XX4821",
                timestampMillis = nowMillis - 3_600_000L,
                confidencePercent = 94,
                suggestedCategoryId = "cat_food",
                notes = "Detected UPI payment of ₹445 to Zomato",
                isDemoData = true
            ),
            DetectionRecordEntity(
                id = "demo_det_2",
                rawSource = TransactionSource.SMS_PASTE.name,
                sourceLabel = "HDFC Bank Alert",
                amountPaise = 1_280_00L,
                direction = DetectionDirection.DEBIT.name,
                merchant = "Swiggy Dineout",
                accountHint = "XX7732",
                timestampMillis = dayMillis(monthKey, 8, 21),
                confidencePercent = 72,
                suggestedCategoryId = "cat_food",
                matchedDuplicateTxId = "demo_tx_food_cur",
                notes = "Possible duplicate of existing Swiggy Dineout transaction",
                isDemoData = true
            )
        )

        return DemoDataset(
            accounts = accounts,
            transactions = transactions,
            creditCards = creditCards,
            loans = loans,
            salaries = salaries,
            budgets = budgets,
            goals = goals,
            goalContributions = goalContributions,
            recurringPayments = recurring,
            detections = detections
        )
    }
}
