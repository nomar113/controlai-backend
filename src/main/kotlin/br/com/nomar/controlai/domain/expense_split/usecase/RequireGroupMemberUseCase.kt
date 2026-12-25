package br.com.nomar.controlai.domain.expense_split.usecase

import br.com.nomar.controlai.domain.auth.RequestContext
import br.com.nomar.controlai.domain.expense_split.exception.ExpenseSplitRejectedException
import br.com.nomar.controlai.domain.expense_split.gateway.FindGroupSplitGateway
import org.springframework.stereotype.Component

// Every user id received as responsible or payer goes through here: it must belong to a member of
// the caller's group (null = shared or not informed, nothing to check)
@Component
class RequireGroupMemberUseCase(
    private val findGroupSplitGateway: FindGroupSplitGateway,
    private val requestContext: RequestContext,
) {
    fun execute(vararg userIds: Long?): Result<Unit> {
        return runCatching {
            val informed = userIds.filterNotNull()
            if (informed.isEmpty()) return@runCatching
            val memberIds = findGroupSplitGateway.execute(requestContext.groupId).getOrThrow().shares.map { it.userId }
            if (!memberIds.containsAll(informed)) throw ExpenseSplitRejectedException.notAGroupMember()
        }
    }
}
