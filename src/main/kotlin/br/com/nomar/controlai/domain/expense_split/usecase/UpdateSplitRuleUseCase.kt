package br.com.nomar.controlai.domain.expense_split.usecase

import br.com.nomar.controlai.domain.auth.RequestContext
import br.com.nomar.controlai.domain.expense_split.entity.GroupSplit
import br.com.nomar.controlai.domain.expense_split.entity.SplitRule
import br.com.nomar.controlai.domain.expense_split.entity.SplitShare
import br.com.nomar.controlai.domain.expense_split.exception.ExpenseSplitRejectedException
import br.com.nomar.controlai.domain.expense_split.gateway.FindGroupSplitGateway
import br.com.nomar.controlai.domain.expense_split.gateway.SaveSplitRuleGateway
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.math.BigDecimal

@Component
class UpdateSplitRuleUseCase(
    private val findGroupSplitGateway: FindGroupSplitGateway,
    private val saveSplitRuleGateway: SaveSplitRuleGateway,
    private val requestContext: RequestContext,
) {

    fun execute(shares: List<SplitShare>): Result<GroupSplit> {
        return runCatching {
            val groupId = requestContext.groupId
            val memberIds = findGroupSplitGateway.execute(groupId).getOrThrow().shares.map { it.userId }.toSet()
            validate(shares, memberIds)
            saveSplitRuleGateway.execute(groupId, shares).getOrThrow()
            logger.info("Split rule updated: groupId={}, userId={}", groupId, requestContext.userId)
            findGroupSplitGateway.execute(groupId).getOrThrow()
        }
    }

    private fun validate(shares: List<SplitShare>, memberIds: Set<Long>) {
        val userIds = shares.map { it.userId }
        if (!memberIds.containsAll(userIds)) throw ExpenseSplitRejectedException.notAGroupMember()
        if (userIds.size != memberIds.size || userIds.toSet() != memberIds) {
            throw ExpenseSplitRejectedException.invalidRule("Informe o percentual de cada membro do grupo uma única vez")
        }
        if (shares.any { it.percentage < BigDecimal.ZERO || it.percentage.stripTrailingZeros().scale() > SplitRule.SCALE }) {
            throw ExpenseSplitRejectedException.invalidRule("Os percentuais devem ser positivos e ter até 2 casas decimais")
        }
        if (shares.sumOf { it.percentage }.compareTo(SplitRule.FULL) != 0) {
            throw ExpenseSplitRejectedException.invalidRule("A soma dos percentuais deve ser 100%")
        }
    }

    companion object {
        private val logger = LoggerFactory.getLogger(UpdateSplitRuleUseCase::class.java)
    }
}
