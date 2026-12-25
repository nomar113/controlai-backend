package br.com.nomar.controlai.application.expense_split.application

import br.com.nomar.controlai.domain.expense_split.entity.SplitRule
import br.com.nomar.controlai.domain.expense_split.entity.SplitShare
import br.com.nomar.controlai.domain.expense_split.gateway.ReleaseMemberReferencesGateway
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

@Component
class ReleaseMemberReferencesProvider(
    private val jdbcTemplate: JdbcTemplate,
    private val transactionTemplate: TransactionTemplate,
) : ReleaseMemberReferencesGateway {

    // Joins the caller's transaction (leaving the group, account purge) when there is one
    override fun execute(groupId: Long?, userId: Long): Result<Unit> {
        return runCatching {
            transactionTemplate.executeWithoutResult {
                USER_REFERENCES.forEach { (table, column) -> clear(table, column, groupId, userId) }
                redistributeShares(groupId, userId)
            }
            logger.info("Member references released: groupId={}, userId={}", groupId ?: "all", userId)
        }
    }

    // Plain SQL also reaches soft deleted rows, which still hold the FK
    private fun clear(table: String, column: String, groupId: Long?, userId: Long) {
        val sql = "UPDATE $table SET $column = NULL WHERE $column = ?"
        if (groupId == null) jdbcTemplate.update(sql, userId)
        else jdbcTemplate.update("$sql AND group_id = ?", userId, groupId)
    }

    private fun redistributeShares(groupId: Long?, userId: Long) {
        val groupIds = jdbcTemplate.queryForList(
            "SELECT group_id FROM group_split_shares WHERE user_id = ? FOR UPDATE", Long::class.java, userId,
        ).filter { groupId == null || it == groupId }

        groupIds.forEach { affectedGroupId ->
            val rescaled = SplitRule.rescale(findOtherShares(affectedGroupId, userId))
            jdbcTemplate.update("DELETE FROM group_split_shares WHERE group_id = ?", affectedGroupId)
            rescaled.forEach { share ->
                jdbcTemplate.update(
                    "INSERT INTO group_split_shares (group_id, user_id, percentage) VALUES (?, ?, ?)",
                    affectedGroupId, share.userId, share.percentage,
                )
            }
        }
    }

    private fun findOtherShares(groupId: Long, userId: Long): List<SplitShare> =
        jdbcTemplate.query(
            """
            SELECT s.user_id, s.percentage
            FROM group_split_shares s
            JOIN group_members m ON m.group_id = s.group_id AND m.user_id = s.user_id
            WHERE s.group_id = ? AND s.user_id <> ?
            ORDER BY m.joined_at, m.id
            """.trimIndent(),
            { rs, _ -> SplitShare(rs.getLong("user_id"), rs.getBigDecimal("percentage")) },
            groupId, userId,
        )

    companion object {
        private val logger = LoggerFactory.getLogger(ReleaseMemberReferencesProvider::class.java)

        // Nullable FKs to users of tables that belong to the group. The account purge adds these
        // tables to the ones its schema coverage test accounts for.
        val USER_REFERENCES: List<Pair<String, String>> = listOf(
            "payment_notifications" to "responsible_user_id",
            "purchase_invoices" to "responsible_user_id",
            "payment_methods" to "default_responsible_user_id",
            "payment_methods" to "payer_user_id",
        )
    }
}
