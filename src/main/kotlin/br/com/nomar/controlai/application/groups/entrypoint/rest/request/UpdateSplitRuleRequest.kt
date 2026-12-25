package br.com.nomar.controlai.application.groups.entrypoint.rest.request

import br.com.nomar.controlai.domain.expense_split.entity.SplitShare
import java.math.BigDecimal

data class UpdateSplitRuleRequest(val shares: List<Share>) {

    data class Share(val userId: Long, val percentage: BigDecimal)

    fun toShares(): List<SplitShare> = shares.map { SplitShare(it.userId, it.percentage) }
}
