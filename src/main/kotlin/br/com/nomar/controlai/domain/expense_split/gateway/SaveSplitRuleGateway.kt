package br.com.nomar.controlai.domain.expense_split.gateway

import br.com.nomar.controlai.domain.expense_split.entity.SplitShare

fun interface SaveSplitRuleGateway {
    fun execute(groupId: Long, shares: List<SplitShare>): Result<Unit>
}
