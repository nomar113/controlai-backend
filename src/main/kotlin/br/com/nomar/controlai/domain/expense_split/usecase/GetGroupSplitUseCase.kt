package br.com.nomar.controlai.domain.expense_split.usecase

import br.com.nomar.controlai.domain.auth.RequestContext
import br.com.nomar.controlai.domain.expense_split.entity.GroupSplit
import br.com.nomar.controlai.domain.expense_split.gateway.FindGroupSplitGateway
import org.springframework.stereotype.Component

@Component
class GetGroupSplitUseCase(
    private val findGroupSplitGateway: FindGroupSplitGateway,
    private val requestContext: RequestContext,
) {
    fun execute(): Result<GroupSplit> = findGroupSplitGateway.execute(requestContext.groupId)
}
