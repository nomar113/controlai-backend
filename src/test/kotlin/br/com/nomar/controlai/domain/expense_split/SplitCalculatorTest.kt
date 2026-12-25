package br.com.nomar.controlai.domain.expense_split

import br.com.nomar.controlai.domain.expense_split.entity.MemberShare
import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import br.com.nomar.controlai.domain.expense_split.entity.SplitExpense
import br.com.nomar.controlai.domain.expense_split.entity.SplitResult
import br.com.nomar.controlai.domain.expense_split.entity.SplitRule
import br.com.nomar.controlai.domain.expense_split.entity.SplitShare
import br.com.nomar.controlai.domain.expense_split.entity.Transfer
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SplitCalculatorTest {

    private val ramon = 1L
    private val aline = 2L
    private val third = 3L

    private fun money(value: String) = BigDecimal(value)
    private fun members(vararg percentages: String) = percentages.mapIndexed { i, pct ->
        MemberShare(userId = i + 1L, name = "Member ${i + 1}", percentage = money(pct), isOldest = i == 0)
    }

    private fun shared(amount: String, payer: Long? = ramon) = SplitExpense(money(amount), Responsible.Shared, payer)
    private fun individual(amount: String, owner: Long, payer: Long? = ramon) =
        SplitExpense(money(amount), Responsible.Member(owner), payer)

    private fun SplitResult.of(userId: Long) = balances.single { it.userId == userId }

    @Test
    fun `half and half - who paid nothing transfers half`() {
        val result = SplitCalculator.calculate(members("50.00", "50.00"), listOf(shared("100.00")))

        assertEquals(money("100.00"), result.total)
        assertEquals(money("100.00"), result.totalShared)
        assertEquals(money("50.00"), result.of(ramon).balance)
        assertEquals(money("-50.00"), result.of(aline).balance)
        assertEquals(listOf(Transfer(aline, ramon, money("50.00"))), result.transfers)
    }

    @Test
    fun `60-40 month of the PRD, with individual expenses`() {
        val result = SplitCalculator.calculate(
            members("60.00", "40.00"),
            listOf(
                shared("2900.00", ramon), shared("1100.00", aline),
                individual("300.00", owner = ramon, payer = ramon), individual("500.00", owner = aline, payer = aline),
            ),
        )

        val r = result.of(ramon)
        assertEquals(listOf("300.00", "2400.00", "2700.00", "3200.00", "500.00").map(::money), listOf(r.individual, r.sharedPart, r.owed, r.paid, r.balance))
        val a = result.of(aline)
        assertEquals(listOf("500.00", "1600.00", "2100.00", "1600.00", "-500.00").map(::money), listOf(a.individual, a.sharedPart, a.owed, a.paid, a.balance))
        assertEquals(listOf(Transfer(aline, ramon, money("500.00"))), result.transfers)
        assertEquals(money("4000.00"), result.totalShared)
        assertEquals(money("4800.00"), result.total)
    }

    @Test
    fun `the leftover cent of a shared expense goes to the oldest member`() {
        val cent = SplitCalculator.calculate(members("50.00", "50.00"), listOf(shared("0.01")))
        assertEquals(money("0.01"), cent.of(ramon).sharedPart)
        assertEquals(money("0.00"), cent.of(aline).sharedPart)

        val three = SplitCalculator.calculate(members("33.34", "33.33", "33.33"), listOf(shared("10.00")))
        assertEquals(listOf("3.34", "3.33", "3.33").map(::money), three.balances.map { it.sharedPart })
    }

    @Test
    fun `a refund reduces what each one owes and still adds up`() {
        val result = SplitCalculator.calculate(members("50.00", "50.00"), listOf(shared("-0.03")))

        assertEquals(money("-0.02"), result.of(ramon).sharedPart)
        assertEquals(money("-0.01"), result.of(aline).sharedPart)
        assertEquals(money("-0.03"), result.total)
    }

    @Test
    fun `an individual expense paid with the other member's card is fully owed`() {
        val result = SplitCalculator.calculate(members("50.00", "50.00"), listOf(individual("80.00", owner = aline, payer = ramon)))

        assertEquals(listOf(Transfer(aline, ramon, money("80.00"))), result.transfers)
        assertEquals(money("0.00"), result.totalShared)
    }

    @Test
    fun `a missing payer or one who left the group falls back to the oldest member`() {
        val result = SplitCalculator.calculate(members("50.00", "50.00"), listOf(shared("10.00", null), shared("10.00", 99L)))

        assertEquals(money("20.00"), result.of(ramon).paid)
    }

    @Test
    fun `an expense of someone who left the group is treated as shared`() {
        val result = SplitCalculator.calculate(members("50.00", "50.00"), listOf(individual("10.00", owner = 99L)))

        assertEquals(money("10.00"), result.totalShared)
    }

    @Test
    fun `a one cent difference is settled`() {
        val result = SplitCalculator.calculate(
            members("50.00", "50.00"),
            listOf(shared("0.01", aline)),
        )

        assertEquals(money("-0.01"), result.of(ramon).balance)
        assertEquals(emptyList(), result.transfers)
    }

    @Test
    fun `three members settle with the fewest transfers`() {
        val result = SplitCalculator.calculate(
            members("33.34", "33.33", "33.33"),
            listOf(individual("30.00", ramon, third), individual("50.00", aline, third)),
        )

        assertEquals(
            listOf(Transfer(aline, third, money("50.00")), Transfer(ramon, third, money("30.00"))),
            result.transfers,
        )
    }

    @Test
    fun `an empty month has no balances to settle`() {
        val result = SplitCalculator.calculate(members("50.00", "50.00"), emptyList())

        assertEquals(money("0.00"), result.total)
        assertEquals(emptyList(), result.transfers)
    }

    @Test
    fun `balances always add up to zero and the parts to the total`() {
        val random = Random(20261225)
        repeat(500) {
            val size = random.nextInt(1, 6)
            val weights = (1..size).map { random.nextInt(1, 100) }
            val group = SplitRule.rescale(weights.mapIndexed { i, w -> SplitShare(i + 1L, w.toBigDecimal()) })
                .ifEmpty { SplitRule.equalShares(listOf(1L)) }
                .mapIndexed { i, share -> MemberShare(share.userId, "M", share.percentage, i == 0) }
            val expenses = (1..random.nextInt(1, 40)).map {
                val owner = random.nextLong(0, size + 1L)
                SplitExpense(
                    BigDecimal.valueOf(random.nextLong(-50_000, 500_000), 2),
                    Responsible.fromUserId(owner.takeIf { it > 0 }),
                    random.nextLong(1, size + 1L),
                )
            }

            val result = SplitCalculator.calculate(group, expenses)

            assertEquals(0, result.balances.sumOf { it.balance }.signum())
            assertEquals(0, expenses.sumOf { it.amount }.compareTo(result.total))
            assertEquals(0, result.balances.sumOf { it.owed }.compareTo(result.total))
            assertTrue(result.transfers.size < size.coerceAtLeast(1) || result.transfers.isEmpty())
        }
    }
}
