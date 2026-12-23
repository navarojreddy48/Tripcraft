package com.example.utils

import com.example.data.models.BudgetAlertLevel
import com.example.data.models.BudgetSummary
import com.example.data.models.CategorySpend
import com.example.data.models.Expense
import com.example.data.models.ExpenseStatus
import com.example.data.models.GroupAnalytics
import com.example.data.models.GroupMember
import com.example.data.models.MemberBalance
import com.example.data.models.MemberBudgetStatus
import com.example.data.models.MemberSpend
import com.example.data.models.Settlement
import com.example.data.models.SettlementSuggestion
import com.example.data.models.SettlementSummary
import com.example.data.models.SplitType
import com.example.data.models.TripBudget
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Financial & geographic calculation engine using integer paise (1 INR = 100 paise)
 * to eliminate IEEE-754 floating-point drift across balances, splits, settlements, and budgets.
 */
object TravelFinanceCalculator {

    fun toPaise(amount: Double): Long = (amount * 100.0).roundToLong()

    fun fromPaise(paise: Long): Double = paise / 100.0

    private fun roundCurrency(value: Double): Double = fromPaise(toPaise(value))

    /**
     * Allocates [amountPaise] across [participants] strictly in whole integer paise so the parts
     * always add up EXACTLY to [amountPaise]. Uses the Largest Remainder Method (Hamilton apportionment)
     * for percentage and share-based splits.
     */
    fun computeSplitPaise(
        amountPaise: Long,
        participants: List<String>,
        splitType: SplitType,
        inputs: Map<String, Double> = emptyMap()
    ): Result<Map<String, Long>> {
        val cleanParticipants = participants.distinct().filter { it.isNotBlank() }
        if (cleanParticipants.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one member to split this expense."))
        }
        if (amountPaise <= 0L) {
            return Result.failure(IllegalArgumentException("Expense amount must be greater than zero."))
        }

        return when (splitType) {
            SplitType.EQUAL -> {
                val base = amountPaise / cleanParticipants.size
                val remainder = amountPaise - (base * cleanParticipants.size)
                val map = LinkedHashMap<String, Long>(cleanParticipants.size)
                cleanParticipants.forEachIndexed { idx, uid ->
                    map[uid] = base + if (idx < remainder) 1L else 0L
                }
                Result.success(map)
            }

            SplitType.EXACT -> {
                val map = LinkedHashMap<String, Long>(cleanParticipants.size)
                var sumPaise = 0L
                for (uid in cleanParticipants) {
                    val raw = inputs[uid] ?: 0.0
                    if (!raw.isFinite() || raw < 0.0) {
                        return Result.failure(IllegalArgumentException("Exact amounts must be zero or greater."))
                    }
                    val p = toPaise(raw)
                    map[uid] = p
                    sumPaise += p
                }
                if (sumPaise != amountPaise) {
                    return Result.failure(
                        IllegalArgumentException(
                            "Exact amounts must add up to ${Formatters.formatCurrency(fromPaise(amountPaise))} " +
                                "(currently ${Formatters.formatCurrency(fromPaise(sumPaise))})."
                        )
                    )
                }
                Result.success(map)
            }

            SplitType.PERCENTAGE -> {
                val pcts = cleanParticipants.map { uid ->
                    val raw = inputs[uid] ?: 0.0
                    if (!raw.isFinite() || raw < 0.0) {
                        return Result.failure(IllegalArgumentException("Percentages must be zero or greater."))
                    }
                    uid to raw
                }
                val totalPct = pcts.sumOf { it.second }
                if (abs(totalPct - 100.0) > 0.1 + 1e-9) {
                    return Result.failure(
                        IllegalArgumentException(
                            "Percentages must add up to between 99.9% and 100.1% (currently ${String.format(java.util.Locale.US, "%.2f", totalPct)}%)."
                        )
                    )
                }
                Result.success(allocateByWeights(amountPaise, pcts, totalPct))
            }

            SplitType.SHARES -> {
                val weights = cleanParticipants.map { uid ->
                    val raw = inputs[uid] ?: 0.0
                    if (!raw.isFinite() || raw < 0.0) {
                        return Result.failure(IllegalArgumentException("Shares must be zero or greater."))
                    }
                    uid to raw
                }
                val totalWeight = weights.sumOf { it.second }
                if (totalWeight <= 0.0) {
                    return Result.failure(IllegalArgumentException("Enter at least one share greater than zero."))
                }
                Result.success(allocateByWeights(amountPaise, weights, totalWeight))
            }
        }
    }

    private fun allocateByWeights(
        amountPaise: Long,
        weights: List<Pair<String, Double>>,
        totalWeight: Double
    ): Map<String, Long> {
        data class Entry(val idx: Int, val uid: String, var paise: Long, val remainder: Double)

        val entries = weights.mapIndexed { idx, (uid, weight) ->
            val exact = (amountPaise.toDouble() * weight) / totalWeight
            val floored = floor(exact).toLong().coerceAtLeast(0L)
            Entry(idx = idx, uid = uid, paise = floored, remainder = exact - floored)
        }
        val remaining = (amountPaise - entries.sumOf { it.paise }).coerceAtLeast(0L).toInt()
        val ranked = entries.sortedWith(
            compareByDescending<Entry> { it.remainder }.thenBy { it.idx }
        )
        for (i in 0 until min(remaining, ranked.size)) {
            ranked[i].paise += 1L
        }
        val result = LinkedHashMap<String, Long>(entries.size)
        entries.forEach { result[it.uid] = it.paise }
        return result
    }

    /**
     * Resolves an expense's per-member share in integer paise.
     * Supports stored unequal splits while remaining 100% backward-compatible with old expenses
     * that only have `splitBetween`.
     */
    fun resolveExpenseSharesPaise(expense: Expense): Map<String, Long> {
        val amountP = toPaise(expense.amount)
        if (amountP <= 0L) return emptyMap()
        if (expense.splitShares.isNotEmpty()) {
            val mapped = LinkedHashMap<String, Long>(expense.splitShares.size)
            var valid = true
            var sum = 0L
            for ((uid, rupeeShare) in expense.splitShares) {
                if (uid.isBlank() || !rupeeShare.isFinite() || rupeeShare < 0.0) {
                    valid = false
                    break
                }
                val p = toPaise(rupeeShare)
                mapped[uid] = p
                sum += p
            }
            if (valid && sum == amountP) {
                return mapped
            }
        }
        val participants = expense.splitBetween.distinct().filter { it.isNotBlank() }
        if (participants.isEmpty()) return emptyMap()
        val base = amountP / participants.size
        val remainder = amountP - (base * participants.size)
        val fallback = LinkedHashMap<String, Long>(participants.size)
        participants.forEachIndexed { idx, uid ->
            fallback[uid] = base + if (idx < remainder) 1L else 0L
        }
        return fallback
    }

    fun computeBalances(
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>
    ): List<MemberBalance> {
        val nameById = mutableMapOf<String, String>()
        members.forEach { nameById[it.userId] = it.name.ifBlank { it.email } }

        val paidPaise = mutableMapOf<String, Long>()
        val sharePaise = mutableMapOf<String, Long>()
        val settlementAdjPaise = mutableMapOf<String, Long>()

        members.forEach {
            paidPaise[it.userId] = 0L
            sharePaise[it.userId] = 0L
            settlementAdjPaise[it.userId] = 0L
        }

        // Only approved expenses affect balances
        val approvedExpenses = expenses.filter { it.parsedStatus == ExpenseStatus.APPROVED }
        for (expense in approvedExpenses) {
            val amountP = toPaise(expense.amount)
            if (expense.paidById.isNotBlank()) {
                paidPaise[expense.paidById] = (paidPaise[expense.paidById] ?: 0L) + amountP
                if (expense.paidById !in nameById) {
                    nameById[expense.paidById] = expense.paidByName.ifBlank { "Traveler" }
                }
            }
            val shares = resolveExpenseSharesPaise(expense)
            shares.forEach { (uid, shareP) ->
                sharePaise[uid] = (sharePaise[uid] ?: 0L) + shareP
                if (uid !in nameById) {
                    nameById[uid] = "Traveler"
                }
            }
        }

        // Completed settlements reduce debt (payer's net rises, receiver's net drops)
        val completedSettlements = settlements.filter { it.isCompleted }
        for (s in completedSettlements) {
            val amountP = toPaise(s.amount)
            settlementAdjPaise[s.fromUserId] = (settlementAdjPaise[s.fromUserId] ?: 0L) + amountP
            settlementAdjPaise[s.toUserId] = (settlementAdjPaise[s.toUserId] ?: 0L) - amountP
            if (s.fromUserId !in nameById) nameById[s.fromUserId] = s.fromUserName
            if (s.toUserId !in nameById) nameById[s.toUserId] = s.toUserName
        }

        val allIds = (members.map { it.userId } + paidPaise.keys + sharePaise.keys + settlementAdjPaise.keys).distinct()
        return allIds.map { uid ->
            val paid = paidPaise[uid] ?: 0L
            val share = sharePaise[uid] ?: 0L
            val netP = paid - share + (settlementAdjPaise[uid] ?: 0L)
            MemberBalance(
                userId = uid,
                name = nameById[uid].orEmpty().ifBlank { "Traveler" },
                totalPaid = fromPaise(paid),
                totalShare = fromPaise(share),
                netBalance = if (abs(netP) <= 1L) 0.0 else fromPaise(netP)
            )
        }.sortedByDescending { it.netBalance }
    }

    data class LeaveGroupEligibility(
        val netBalance: Double,
        val hasNonZeroBalance: Boolean,
        val pendingExpenseCount: Int,
        val pendingSettlementCount: Int
    ) {
        val canLeave: Boolean
            get() = !hasNonZeroBalance && pendingExpenseCount == 0 && pendingSettlementCount == 0

        fun blockingReasons(currency: String = Formatters.DEFAULT_CURRENCY_CODE): List<String> = buildList {
            if (hasNonZeroBalance) {
                add("Your balance must be ₹0.00 (currently ${Formatters.formatCurrency(netBalance, currency)}).")
            }
            if (pendingExpenseCount > 0) {
                val label = if (pendingExpenseCount == 1) "1 pending expense" else "$pendingExpenseCount pending expenses"
                add("You are the payer or a participant in $label.")
            }
            if (pendingSettlementCount > 0) {
                val label = if (pendingSettlementCount == 1) "1 pending settlement" else "$pendingSettlementCount pending settlements"
                add("You are part of $label.")
            }
        }
    }

    fun evaluateLeaveGroupEligibility(
        userId: String,
        balances: List<MemberBalance>,
        expenses: List<Expense>,
        settlements: List<Settlement>
    ): LeaveGroupEligibility {
        val netBalance = balances.firstOrNull { it.userId == userId }?.netBalance ?: 0.0
        val hasNonZero = abs(toPaise(netBalance)) > 1L
        val pendingExpenses = expenses.count { exp ->
            exp.parsedStatus == ExpenseStatus.PENDING && (
                exp.paidById == userId ||
                    userId in exp.splitBetween ||
                    userId in exp.splitShares.keys
                )
        }
        val pendingSettlements = settlements.count { s ->
            !s.isCompleted && (
                s.fromUserId == userId ||
                    s.toUserId == userId ||
                    s.createdByUid == userId
                )
        }
        return LeaveGroupEligibility(
            netBalance = netBalance,
            hasNonZeroBalance = hasNonZero,
            pendingExpenseCount = pendingExpenses,
            pendingSettlementCount = pendingSettlements
        )
    }

    fun computeSettlementSuggestions(
        balances: List<MemberBalance>,
        settlements: List<Settlement> = emptyList()
    ): List<SettlementSuggestion> {
        data class Ledger(val userId: String, val name: String, var amountPaise: Long)

        val pendingAdjPaise = mutableMapOf<String, Long>()
        val nameById = mutableMapOf<String, String>()
        balances.forEach { nameById[it.userId] = it.name }

        for (s in settlements.filterNot { it.isCompleted }) {
            val amountP = toPaise(s.amount)
            pendingAdjPaise[s.fromUserId] = (pendingAdjPaise[s.fromUserId] ?: 0L) + amountP
            pendingAdjPaise[s.toUserId] = (pendingAdjPaise[s.toUserId] ?: 0L) - amountP
            if (s.fromUserId !in nameById) nameById[s.fromUserId] = s.fromUserName
            if (s.toUserId !in nameById) nameById[s.toUserId] = s.toUserName
        }

        val adjustedNetPaise = mutableMapOf<String, Long>()
        balances.forEach { b ->
            adjustedNetPaise[b.userId] = toPaise(b.netBalance) + (pendingAdjPaise[b.userId] ?: 0L)
        }
        pendingAdjPaise.forEach { (uid, delta) ->
            if (uid !in adjustedNetPaise) adjustedNetPaise[uid] = delta
        }

        val debtors = adjustedNetPaise
            .map { (uid, netP) -> Ledger(uid, nameById[uid].orEmpty().ifBlank { "Traveler" }, -netP) }
            .filter { it.amountPaise > 1L }
            .sortedByDescending { it.amountPaise }
            .toMutableList()

        val creditors = adjustedNetPaise
            .map { (uid, netP) -> Ledger(uid, nameById[uid].orEmpty().ifBlank { "Traveler" }, netP) }
            .filter { it.amountPaise > 1L }
            .sortedByDescending { it.amountPaise }
            .toMutableList()

        val suggestions = mutableListOf<SettlementSuggestion>()
        var dIdx = 0
        var cIdx = 0
        while (dIdx < debtors.size && cIdx < creditors.size) {
            val debtor = debtors[dIdx]
            val creditor = creditors[cIdx]
            val transferP = min(debtor.amountPaise, creditor.amountPaise)
            if (transferP >= 1L) {
                suggestions.add(
                    SettlementSuggestion(
                        fromUserId = debtor.userId,
                        fromUserName = debtor.name,
                        toUserId = creditor.userId,
                        toUserName = creditor.name,
                        amount = fromPaise(transferP)
                    )
                )
            }
            debtor.amountPaise -= transferP
            creditor.amountPaise -= transferP
            if (debtor.amountPaise <= 1L) dIdx++
            if (creditor.amountPaise <= 1L) cIdx++
        }
        return suggestions
    }

    fun computeGroupAnalytics(
        expenses: List<Expense>,
        settlements: List<Settlement>,
        members: List<GroupMember>
    ): GroupAnalytics {
        val approved = expenses.filter { it.parsedStatus == ExpenseStatus.APPROVED }
        val pending = expenses.filter { it.parsedStatus == ExpenseStatus.PENDING }
        val totalPaise = approved.sumOf { toPaise(it.amount) }
        val totalExpenditure = fromPaise(totalPaise)

        val categoryBreakdown = approved
            .groupBy { it.parsedCategory.label }
            .map { (cat, list) ->
                val catPaise = list.sumOf { toPaise(it.amount) }
                val catTotal = fromPaise(catPaise)
                val pct = if (totalPaise > 0L) roundCurrency((catPaise.toDouble() / totalPaise.toDouble()) * 100.0) else 0.0
                CategorySpend(category = cat, amount = catTotal, percentage = pct)
            }
            .sortedByDescending { it.amount }

        val memberNames = members.associate { it.userId to it.name.ifBlank { it.email } }
        val memberTotalsPaise = mutableMapOf<String, Long>()
        approved.forEach { exp ->
            memberTotalsPaise[exp.paidById] = (memberTotalsPaise[exp.paidById] ?: 0L) + toPaise(exp.amount)
        }
        val memberSpending = memberTotalsPaise
            .map { (uid, amtP) ->
                MemberSpend(
                    userId = uid,
                    name = memberNames[uid] ?: approved.firstOrNull { it.paidById == uid }?.paidByName.orEmpty().ifBlank { "Traveler" },
                    amount = fromPaise(amtP)
                )
            }
            .sortedByDescending { it.amount }

        val completedSettlements = settlements.filter { it.isCompleted }
        val pendingSettlements = settlements.filter { !it.isCompleted }
        val settlementSummary = SettlementSummary(
            totalSettled = fromPaise(completedSettlements.sumOf { toPaise(it.amount) }),
            pendingAmount = fromPaise(pendingSettlements.sumOf { toPaise(it.amount) }),
            completedCount = completedSettlements.size,
            pendingCount = pendingSettlements.size
        )

        return GroupAnalytics(
            totalExpenditure = totalExpenditure,
            approvedCount = approved.size,
            pendingCount = pending.size,
            categoryBreakdown = categoryBreakdown,
            memberSpending = memberSpending,
            settlementSummary = settlementSummary
        )
    }

    /**
     * Computes group budget & per-member budget status strictly from APPROVED expenses.
     * Pending and rejected expenses never count toward utilization or alerts.
     */
    fun computeBudgetSummary(
        budget: TripBudget?,
        members: List<GroupMember>,
        expenses: List<Expense>
    ): BudgetSummary {
        val approved = expenses.filter { it.parsedStatus == ExpenseStatus.APPROVED }
        val totalBudgetP = toPaise(budget?.totalBudget ?: 0.0)
        val totalSpentP = approved.sumOf { toPaise(it.amount) }
        val remainingP = totalBudgetP - totalSpentP
        val utilization = if (totalBudgetP > 0L) {
            roundCurrency((totalSpentP.toDouble() / totalBudgetP.toDouble()) * 100.0)
        } else {
            0.0
        }
        val groupAlert = if (totalBudgetP > 0L) alertLevelForUtilization(utilization) else BudgetAlertLevel.NONE

        // Member approved spending is tracked by each member's approved share
        val memberSharePaise = mutableMapOf<String, Long>()
        for (exp in approved) {
            val shares = resolveExpenseSharesPaise(exp)
            shares.forEach { (uid, shareP) ->
                memberSharePaise[uid] = (memberSharePaise[uid] ?: 0L) + shareP
            }
        }

        val memberLimits = budget?.memberLimits.orEmpty()
        val memberStatuses = members.map { member ->
            val limitP = toPaise(memberLimits[member.userId] ?: 0.0)
            val spentP = memberSharePaise[member.userId] ?: 0L
            val remP = limitP - spentP
            val pct = if (limitP > 0L) roundCurrency((spentP.toDouble() / limitP.toDouble()) * 100.0) else 0.0
            MemberBudgetStatus(
                userId = member.userId,
                name = member.name.ifBlank { member.email },
                limitAmount = fromPaise(limitP),
                approvedSpent = fromPaise(spentP),
                remaining = fromPaise(remP),
                utilizationPercent = pct,
                alertLevel = if (limitP > 0L) alertLevelForUtilization(pct) else BudgetAlertLevel.NONE
            )
        }.sortedByDescending { it.approvedSpent }

        return BudgetSummary(
            totalBudget = fromPaise(totalBudgetP),
            totalApprovedSpent = fromPaise(totalSpentP),
            remainingBudget = fromPaise(remainingP),
            utilizationPercent = utilization,
            currency = budget?.currency?.ifBlank { Formatters.DEFAULT_CURRENCY_CODE } ?: Formatters.DEFAULT_CURRENCY_CODE,
            alertLevel = groupAlert,
            memberStatuses = memberStatuses
        )
    }

    fun alertLevelForUtilization(utilizationPercent: Double): BudgetAlertLevel = when {
        utilizationPercent >= 100.0 -> BudgetAlertLevel.EXCEEDED
        utilizationPercent >= 90.0 -> BudgetAlertLevel.CRITICAL_90
        utilizationPercent >= 75.0 -> BudgetAlertLevel.WARNING_75
        else -> BudgetAlertLevel.NONE
    }

    /**
     * Returns newly crossed threshold codes ("75", "90", "100") not yet present in [alreadyNotified].
     */
    fun newlyCrossedThresholds(utilizationPercent: Double, alreadyNotified: List<String>): List<String> {
        val thresholds = listOf(75.0 to "75", 90.0 to "90", 100.0 to "100")
        return thresholds
            .filter { (limit, key) -> utilizationPercent >= limit && key !in alreadyNotified }
            .map { it.second }
    }

    /**
     * Great-circle Haversine distance in kilometers between two latitude/longitude points.
     */
    fun haversineDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }

    /**
     * Estimates city/intercity surface travel duration in minutes from straight-line distance.
     */
    fun estimateTravelMinutes(distanceKm: Double): Int {
        if (distanceKm <= 0.05) return 2
        val effectiveRoadKm = distanceKm * 1.25
        val avgSpeedKmh = when {
            effectiveRoadKm < 5.0 -> 20.0
            effectiveRoadKm < 30.0 -> 35.0
            else -> 55.0
        }
        return ((effectiveRoadKm / avgSpeedKmh) * 60.0).roundToInt().coerceAtLeast(3)
    }
}
