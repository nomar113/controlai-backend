package br.com.nomar.controlai.domain.expense_split.gateway

import br.com.nomar.controlai.domain.expense_split.entity.GroupSplit

fun interface FindGroupSplitGateway {
    fun execute(groupId: Long): Result<GroupSplit>
}
