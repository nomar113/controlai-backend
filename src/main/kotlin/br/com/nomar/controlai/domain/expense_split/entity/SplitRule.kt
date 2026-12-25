package br.com.nomar.controlai.domain.expense_split.entity

import java.math.BigDecimal
import java.math.RoundingMode

// Percentages have 2 decimal places and always add up to exactly 100. What the rounding leaves
// over goes to the oldest member, who is the first id of the list.
object SplitRule {

    val FULL: BigDecimal = BigDecimal("100.00")
    const val SCALE = 2

    fun equalShares(userIdsOldestFirst: List<Long>): List<SplitShare> =
        proportional(userIdsOldestFirst.map { SplitShare(it, BigDecimal.ONE) })

    // Scales the remaining shares back to 100 after a member leaves. An empty result means "no
    // saved rule" (equal parts): fewer than two members left, or nothing to be proportional to.
    fun rescale(remainingOldestFirst: List<SplitShare>): List<SplitShare> {
        if (remainingOldestFirst.size < 2) return emptyList()
        if (remainingOldestFirst.sumOf { it.percentage }.signum() == 0) return emptyList()
        return proportional(remainingOldestFirst)
    }

    private fun proportional(weights: List<SplitShare>): List<SplitShare> {
        if (weights.isEmpty()) return emptyList()
        val totalWeight = weights.sumOf { it.percentage }
        val truncated = weights.map {
            it.copy(percentage = it.percentage.multiply(FULL).divide(totalWeight, SCALE, RoundingMode.DOWN))
        }
        val leftover = FULL - truncated.sumOf { it.percentage }
        return truncated.mapIndexed { index, share ->
            if (index == 0) share.copy(percentage = share.percentage + leftover) else share
        }
    }
}
