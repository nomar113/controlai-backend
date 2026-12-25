package br.com.nomar.controlai.application.groups.entrypoint.rest.response

import br.com.nomar.controlai.domain.expense_split.entity.GroupSplit
import java.math.BigDecimal
import java.time.Instant

data class GroupMembersResponse(
    val members: List<Member>,
    val splitRuleIsDefault: Boolean,
) {
    data class Member(
        val userId: Long,
        val name: String,
        val joinedAt: Instant,
        val sharePercentage: BigDecimal,
        val isOldest: Boolean,
    )

    companion object {
        fun from(split: GroupSplit) = GroupMembersResponse(
            members = split.members.map { (share, joinedAt) ->
                Member(share.userId, share.name, joinedAt, share.percentage, share.isOldest)
            },
            splitRuleIsDefault = split.ruleIsDefault,
        )
    }
}
