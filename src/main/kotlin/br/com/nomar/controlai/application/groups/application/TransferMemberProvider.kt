package br.com.nomar.controlai.application.groups.application

import br.com.nomar.controlai.domain.expense_split.gateway.ReleaseMemberReferencesGateway
import br.com.nomar.controlai.domain.expense_split.gateway.SaveSplitRuleGateway
import br.com.nomar.controlai.domain.groups.gateway.MoveUserToGroupGateway
import br.com.nomar.controlai.domain.groups.gateway.TransferMemberGateway
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

@Component
class TransferMemberProvider(
    private val releaseMemberReferencesGateway: ReleaseMemberReferencesGateway,
    private val moveUserToGroupGateway: MoveUserToGroupGateway,
    private val saveSplitRuleGateway: SaveSplitRuleGateway,
    private val transactionTemplate: TransactionTemplate,
) : TransferMemberGateway {

    // One transaction: if the move fails, the old group keeps the member's references
    override fun execute(userId: Long, fromGroupId: Long, toGroupId: Long): Result<Unit> {
        return runCatching {
            transactionTemplate.executeWithoutResult {
                releaseMemberReferencesGateway.execute(fromGroupId, userId).getOrThrow()
                moveUserToGroupGateway.execute(userId, toGroupId).getOrThrow()
                saveSplitRuleGateway.execute(toGroupId, emptyList()).getOrThrow()
            }
        }
    }
}
