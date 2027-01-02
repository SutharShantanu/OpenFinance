package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.SplitupTotals
import com.example.platform.google.ShadowKeystore
import com.example.platform.widgets.loadWidgetData
import com.example.ui.screens.home.HomeViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** The figures on Home from real records, through the database and the view model. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, instrumentedPackages = ["com.example.core.security"], shadows = [ShadowKeystore::class])
class HomeFiguresTest {
    @Test
    fun `coverage and what is left count Splitup and IOUs once, and match net worth and the widget`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        val prefs = UserPreferencesRepository(context)
        val repo = FinanceRepository(db.dao(), prefs, db)
        repo.saveAccount(AccountEntity(name = "Savings", openingBalancePaise = 50_000_00))
        repo.saveLoan(LoanEntity(name = "Loan", lender = "Bank", originalPrincipalPaise = 90_000_00, verifiedOutstandingPaise = 90_000_00, interestRateBps = 0, emiAmountPaise = 9_000_00, startDateMillis = System.currentTimeMillis(), tenureMonths = 10))
        repo.savePersonDebt(PersonDebtEntity(personName = "A", direction = "LENT", amountPaise = 4_000_00))
        repo.savePersonDebt(PersonDebtEntity(personName = "B", direction = "BORROWED", amountPaise = 9_000_00))
        prefs.saveSplitupToken("test")
        prefs.saveSplitupTotals(SplitupTotals(owedPaise = 6_000_00, owePaise = 1_000_00, updatedMillis = 1))

        val vm = HomeViewModel(repo, prefs)
        val watch = vm.viewModelScope.launch { vm.uiState.collect {} }
        val end = System.currentTimeMillis() + 20_000
        fun ready() = vm.uiState.value.let { !it.isLoading && it.prefs.splitup.owedPaise > 0L && it.debtPosition.debtPaise == 1_00_000_00L }
        while (!ready() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(10) }
        watch.cancel()
        val home = vm.uiState.value
        val p = home.debtPosition
        assertEquals(listOf(60_000_00L, 1_00_000_00L, 60L, -40_000_00L), listOf(p.savingsPaise, p.debtPaise, p.coveragePercent.toLong(), p.netPaise))
        // Without investments both are the same sum.
        assertEquals(home.netWorthPaise, p.netPaise)
        assertEquals(p, loadWidgetData(repo, prefs).position)
        vm.viewModelScope.cancel()
        prefs.saveSplitupToken(null)
    }
}
