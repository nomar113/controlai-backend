package br.com.nomar.controlai.domain.expense_split.entity

import java.time.Instant

data class GroupSplitMember(val share: MemberShare, val joinedAt: Instant)

// Members oldest first, with their percentages already resolved: the saved rule, or equal parts
// when the group has none (ruleIsDefault)
data class GroupSplit(val members: List<GroupSplitMember>, val ruleIsDefault: Boolean) {
    val shares: List<MemberShare> get() = members.map { it.share }
    val oldestUserId: Long get() = members.first().share.userId

    fun resolvePayer(payerUserId: Long?): Long = payerUserId?.takeIf { id -> shares.any { it.userId == id } } ?: oldestUserId
}
