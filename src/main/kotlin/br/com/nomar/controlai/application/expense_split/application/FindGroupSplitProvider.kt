package br.com.nomar.controlai.application.expense_split.application

import br.com.nomar.controlai.domain.expense_split.entity.GroupSplit
import br.com.nomar.controlai.domain.expense_split.entity.GroupSplitMember
import br.com.nomar.controlai.domain.expense_split.entity.MemberShare
import br.com.nomar.controlai.domain.expense_split.entity.SplitRule
import br.com.nomar.controlai.domain.expense_split.gateway.FindGroupSplitGateway
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.Instant

@Component
class FindGroupSplitProvider(
    private val jdbcTemplate: JdbcTemplate,
) : FindGroupSplitGateway {

    override fun execute(groupId: Long): Result<GroupSplit> {
        return runCatching {
            val rows = findMembersOldestFirst(groupId)
            if (rows.isEmpty()) throw NoSuchElementException("Group has no members: $groupId")

            // A rule that does not cover exactly the current members is not usable
            val hasSavedRule = rows.sumOf { it.savedPercentage ?: BigDecimal.ZERO }.compareTo(SplitRule.FULL) == 0 &&
                rows.all { it.savedPercentage != null }
            val equalShares = SplitRule.equalShares(rows.map { it.userId }).associate { it.userId to it.percentage }

            GroupSplit(
                members = rows.mapIndexed { index, row ->
                    val percentage = if (hasSavedRule) row.savedPercentage!! else equalShares.getValue(row.userId)
                    GroupSplitMember(MemberShare(row.userId, row.name, percentage, isOldest = index == 0), row.joinedAt)
                },
                ruleIsDefault = !hasSavedRule,
            )
        }
    }

    private fun findMembersOldestFirst(groupId: Long): List<MemberRow> =
        jdbcTemplate.query(
            """
            SELECT m.user_id, u.name, m.joined_at, s.percentage
            FROM group_members m
            JOIN users u ON u.id = m.user_id
            LEFT JOIN group_split_shares s ON s.group_id = m.group_id AND s.user_id = m.user_id
            WHERE m.group_id = ?
            ORDER BY m.joined_at, m.id
            """.trimIndent(),
            { rs, _ ->
                MemberRow(rs.getLong("user_id"), rs.getString("name"), rs.getTimestamp("joined_at").toInstant(), rs.getBigDecimal("percentage"))
            },
            groupId,
        )

    private data class MemberRow(val userId: Long, val name: String, val joinedAt: Instant, val savedPercentage: BigDecimal?)
}
