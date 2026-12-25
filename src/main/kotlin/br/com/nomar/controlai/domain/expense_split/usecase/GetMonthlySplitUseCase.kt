package br.com.nomar.controlai.domain.expense_split.usecase

import br.com.nomar.controlai.domain.auth.RequestContext
import br.com.nomar.controlai.domain.expense_split.SplitCalculator
import br.com.nomar.controlai.domain.expense_split.entity.MonthlySplit
import br.com.nomar.controlai.domain.expense_split.gateway.FindGroupSplitGateway
import br.com.nomar.controlai.domain.expense_split.gateway.FindMonthSplitExpensesGateway
import org.springframework.stereotype.Component
import java.time.YearMonth

// Always uses the current rule, so changing it recalculates past months too
@Component
class GetMonthlySplitUseCase(
    private val findGroupSplitGateway: FindGroupSplitGateway,
    private val findMonthSplitExpensesGateway: FindMonthSplitExpensesGateway,
    private val requestContext: RequestContext,
) {
    fun execute(yearMonth: YearMonth): Result<MonthlySplit> {
        return runCatching {
            val expenses = findMonthSplitExpensesGateway.execute(requestContext.groupId, yearMonth).getOrThrow()
            val split = findGroupSplitGateway.execute(requestContext.groupId).getOrThrow()
            MonthlySplit(yearMonth, SplitCalculator.calculate(split.shares, expenses), split.ruleIsDefault)
        }
    }
}
