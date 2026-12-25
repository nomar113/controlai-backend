package br.com.nomar.controlai.domain.expense_split

import br.com.nomar.controlai.domain.expense_split.entity.SplitRule
import br.com.nomar.controlai.domain.expense_split.entity.SplitShare
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import kotlin.test.assertEquals

class SplitRuleTest {

    private fun shares(vararg values: Pair<Long, String>) = values.map { (id, pct) -> SplitShare(id, BigDecimal(pct)) }

    @Test
    fun `two members get half each`() {
        assertEquals(shares(1L to "50.00", 2L to "50.00"), SplitRule.equalShares(listOf(1, 2)))
    }

    @Test
    fun `with three members the leftover goes to the oldest`() {
        assertEquals(shares(7L to "33.34", 1L to "33.33", 2L to "33.33"), SplitRule.equalShares(listOf(7, 1, 2)))
    }

    @Test
    fun `equal shares add up to 100 for any group size`() {
        (1L..20L).forEach { size ->
            assertEquals(SplitRule.FULL, SplitRule.equalShares((1..size).toList()).sumOf { it.percentage })
        }
    }

    @Test
    fun `rescaling keeps the proportion between the remaining members`() {
        assertEquals(shares(1L to "75.00", 2L to "25.00"), SplitRule.rescale(shares(1L to "60.00", 2L to "20.00")))
    }

    @Test
    fun `a rule with fewer than two members left, or only zeros, falls back to the default`() {
        assertEquals(emptyList(), SplitRule.rescale(shares(1L to "60.00")))
        assertEquals(emptyList(), SplitRule.rescale(shares(1L to "0.00", 2L to "0.00")))
    }
}
