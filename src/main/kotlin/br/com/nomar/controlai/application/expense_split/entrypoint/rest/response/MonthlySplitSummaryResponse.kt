package br.com.nomar.controlai.application.expense_split.entrypoint.rest.response

import br.com.nomar.controlai.domain.expense_split.entity.MemberBalance
import br.com.nomar.controlai.domain.expense_split.entity.MonthlySplit
import java.math.BigDecimal

data class MonthlySplitSummaryResponse(
    val month: String,
    val total: BigDecimal,
    val totalShared: BigDecimal,
    val members: List<Member>,
    val transfers: List<Transfer>,
    val splitRuleIsDefault: Boolean,
) {
    data class Member(
        val userId: Long,
        val name: String,
        val sharePercentage: BigDecimal,
        val individual: BigDecimal,
        val sharedPart: BigDecimal,
        val owed: BigDecimal,
        val paid: BigDecimal,
        val balance: BigDecimal,
    ) {
        companion object {
            fun from(member: MemberBalance) = Member(
                userId = member.userId,
                name = member.name,
                sharePercentage = member.percentage,
                individual = member.individual,
                sharedPart = member.sharedPart,
                owed = member.owed,
                paid = member.paid,
                balance = member.balance,
            )
        }
    }

    data class Transfer(
        val fromUserId: Long,
        val fromName: String,
        val toUserId: Long,
        val toName: String,
        val amount: BigDecimal,
    )

    companion object {
        fun from(split: MonthlySplit): MonthlySplitSummaryResponse {
            val names = split.result.balances.associate { it.userId to it.name }
            return MonthlySplitSummaryResponse(
                month = split.month.toString(),
                total = split.result.total,
                totalShared = split.result.totalShared,
                members = split.result.balances.map(Member::from),
                transfers = split.result.transfers.map { (from, to, amount) ->
                    Transfer(from, names.getValue(from), to, names.getValue(to), amount)
                },
                splitRuleIsDefault = split.ruleIsDefault,
            )
        }
    }
}
