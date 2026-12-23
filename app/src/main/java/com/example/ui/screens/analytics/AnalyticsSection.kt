package com.example.ui.screens.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.models.Expense
import com.example.data.models.ExpenseStatus
import com.example.data.models.GroupAnalytics
import com.example.ui.components.ChartSlice
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InteractiveDonutChart
import com.example.ui.components.InteractiveHorizontalBarChart
import com.example.ui.components.MetricSummaryTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelChartPalette
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters

@Composable
fun AnalyticsSection(
    analytics: GroupAnalytics?,
    expenses: List<Expense>
) {
    // Derive fallback breakdown strictly from approved expenses if backend analytics object is partial
    val approvedExpenses = remember(expenses) {
        expenses.filter { it.parsedStatus == ExpenseStatus.APPROVED }
    }

    val totalSpend = analytics?.totalExpenditure?.takeIf { it > 0.0 }
        ?: approvedExpenses.sumOf { it.amount }

    val categorySlices = remember(analytics, approvedExpenses) {
        val categories = analytics?.categoryBreakdown
        val raw = if (!categories.isNullOrEmpty()) {
            categories.map { it.category to it.amount }
        } else {
            approvedExpenses
                .groupBy { it.parsedCategory.label }
                .map { (cat, list) -> cat to list.sumOf { it.amount } }
                .sortedByDescending { it.second }
        }
        raw.mapIndexed { idx, (label, amount) ->
            ChartSlice(
                label = label,
                amount = amount,
                color = TravelChartPalette[idx % TravelChartPalette.size]
            )
        }
    }

    val memberSlices = remember(analytics, approvedExpenses) {
        val members = analytics?.memberSpending
        val raw = if (!members.isNullOrEmpty()) {
            members.map { it.name to it.amount }
        } else {
            approvedExpenses
                .groupBy { it.paidByName.ifBlank { "Member" } }
                .map { (name, list) -> name to list.sumOf { it.amount } }
                .sortedByDescending { it.second }
        }
        raw.mapIndexed { idx, (label, amount) ->
            ChartSlice(
                label = label,
                amount = amount,
                color = TravelChartPalette[idx % TravelChartPalette.size]
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Expense Analytics",
            style = MaterialTheme.typography.titleMedium.copy(
                color = MainText,
                fontWeight = FontWeight.Bold
            )
        )

        if (totalSpend <= 0.0 && expenses.isEmpty()) {
            EmptyStateCard(
                title = "No analytics data yet",
                description = "Approve group expenses to see interactive category breakdowns, member spend comparisons, and settlement progress.",
                icon = Icons.Outlined.PieChart
            )
            return
        }

        // Top KPI Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricSummaryTile(
                label = "Total Expenditure",
                value = Formatters.formatCompactAmount(totalSpend),
                icon = Icons.Outlined.AccountBalanceWallet,
                accentColor = PrimaryIndigo,
                accentSoft = PrimaryIndigoSoft,
                modifier = Modifier.weight(1f)
            )
            MetricSummaryTile(
                label = "Approved Items",
                value = (analytics?.approvedCount ?: approvedExpenses.size).toString(),
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                accentColor = SuccessGreen,
                accentSoft = SuccessSoft,
                modifier = Modifier.weight(1f)
            )
        }

        // Category-wise Spending Donut Chart
        TravelCard {
            SectionHeader(title = "Category-Wise Spending")
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Tap any slice or category row to inspect its share.",
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
            Spacer(Modifier.height(14.dp))
            InteractiveDonutChart(slices = categorySlices)
        }

        // Individual Member Spending Bar Chart
        TravelCard {
            SectionHeader(title = "Individual Member Spending")
            Spacer(Modifier.height(12.dp))
            InteractiveHorizontalBarChart(items = memberSlices)
        }

        // Settlement Summary
        val settlementSummary = analytics?.settlementSummary
        TravelCard {
            SectionHeader(title = "Settlement Summary")
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricSummaryTile(
                    label = "Settled (${settlementSummary?.completedCount ?: 0})",
                    value = Formatters.formatCompactAmount(settlementSummary?.totalSettled ?: 0.0),
                    icon = Icons.Outlined.CheckCircle,
                    accentColor = SuccessGreen,
                    accentSoft = SuccessSoft,
                    modifier = Modifier.weight(1f)
                )
                MetricSummaryTile(
                    label = "Pending (${settlementSummary?.pendingCount ?: 0})",
                    value = Formatters.formatCompactAmount(settlementSummary?.pendingAmount ?: 0.0),
                    icon = Icons.Outlined.HourglassTop,
                    accentColor = WarningAmber,
                    accentSoft = WarningSoft,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
