package br.com.nomar.controlai.domain.expense_split

import br.com.nomar.controlai.domain.expense_split.entity.MemberBalance
import br.com.nomar.controlai.domain.expense_split.entity.MemberShare
import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import br.com.nomar.controlai.domain.expense_split.entity.SplitExpense
import br.com.nomar.controlai.domain.expense_split.entity.SplitResult
import br.com.nomar.controlai.domain.expense_split.entity.Transfer
import java.math.BigDecimal
import java.math.RoundingMode

// Who paid what, who owes what and the transfers that settle the month. Works in cents, so the
// parts of every shared expense add up to its exact amount and the balances add up to zero.
object SplitCalculator {

    private const val SETTLED_TOLERANCE_CENTS = 1L
    private const val FULL_IN_BASIS_POINTS = 10_000L

    fun calculate(members: List<MemberShare>, expenses: List<SplitExpense>): SplitResult {
        require(members.isNotEmpty()) { "A group has at least one member" }
        val oldestId = (members.firstOrNull { it.isOldest } ?: members.first()).userId
        val accounts = members.associate { it.userId to Account() }

        expenses.forEach { expense ->
            val cents = toCents(expense.amount)
            (accounts[expense.payerUserId] ?: accounts.getValue(oldestId)).paid += cents
            // An expense of someone who is no longer a member is treated as shared; leaving the
            // group already clears these references, so this is only a safety net
            val owner = accounts[expense.responsible.toUserId()]
            if (owner != null) owner.individual += cents
            else splitShared(cents, members, oldestId).forEach { (userId, part) -> accounts.getValue(userId).shared += part }
        }

        return SplitResult(
            total = toMoney(accounts.values.sumOf { it.paid }),
            totalShared = toMoney(accounts.values.sumOf { it.shared }),
            balances = members.map { balanceOf(it, accounts.getValue(it.userId)) },
            transfers = settle(members.associate { it.userId to accounts.getValue(it.userId).balance }),
        )
    }

    // Long division truncates towards zero, for refunds (negative amounts) too
    private fun splitShared(cents: Long, members: List<MemberShare>, oldestId: Long): Map<Long, Long> {
        val parts = members.associate { it.userId to cents * toBasisPoints(it.percentage) / FULL_IN_BASIS_POINTS }
        val leftover = cents - parts.values.sum()
        return parts + (oldestId to parts.getValue(oldestId) + leftover)
    }

    // Greedy: the largest debtor pays the largest creditor until everyone is settled
    private fun settle(balances: Map<Long, Long>): List<Transfer> {
        val open = balances.toMutableMap()
        val transfers = mutableListOf<Transfer>()
        while (true) {
            val debtor = open.minBy { it.value }
            val creditor = open.maxBy { it.value }
            val cents = minOf(-debtor.value, creditor.value)
            if (cents <= SETTLED_TOLERANCE_CENTS) return transfers
            val (from, to) = debtor.key to creditor.key
            transfers += Transfer(from, to, toMoney(cents))
            open[from] = open.getValue(from) + cents
            open[to] = open.getValue(to) - cents
        }
    }

    private fun balanceOf(member: MemberShare, account: Account) = MemberBalance(
        userId = member.userId,
        name = member.name,
        percentage = member.percentage,
        individual = toMoney(account.individual),
        sharedPart = toMoney(account.shared),
        owed = toMoney(account.owed),
        paid = toMoney(account.paid),
        balance = toMoney(account.balance),
    )

    private fun toCents(amount: BigDecimal): Long = amount.setScale(2, RoundingMode.HALF_UP).unscaledValue().longValueExact()
    private fun toMoney(cents: Long): BigDecimal = BigDecimal.valueOf(cents, 2)
    private fun toBasisPoints(percentage: BigDecimal): Long = percentage.movePointRight(2).longValueExact()

    private class Account(var individual: Long = 0, var shared: Long = 0, var paid: Long = 0) {
        val owed get() = individual + shared
        val balance get() = paid - owed
    }
}
