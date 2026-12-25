package br.com.nomar.controlai.application.expense_split.application

import br.com.nomar.controlai.domain.expense_split.entity.SplitShare
import br.com.nomar.controlai.domain.expense_split.gateway.SaveSplitRuleGateway
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

@Component
class SaveSplitRuleProvider(
    private val jdbcTemplate: JdbcTemplate,
    private val transactionTemplate: TransactionTemplate,
) : SaveSplitRuleGateway {

    // An empty list goes back to the default rule (equal parts)
    override fun execute(groupId: Long, shares: List<SplitShare>): Result<Unit> {
        return runCatching {
            transactionTemplate.executeWithoutResult {
                jdbcTemplate.update("DELETE FROM group_split_shares WHERE group_id = ?", groupId)
                shares.forEach { share ->
                    jdbcTemplate.update(
                        "INSERT INTO group_split_shares (group_id, user_id, percentage) VALUES (?, ?, ?)",
                        groupId, share.userId, share.percentage,
                    )
                }
            }
        }
    }
}
