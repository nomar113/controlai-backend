package br.com.nomar.controlai.application.expense_split.application

import br.com.nomar.controlai.application.budget.application.BudgetPeriodResolver
import br.com.nomar.controlai.application.budget.application.BudgetPeriodSqlSupport
import br.com.nomar.controlai.application.budget.entrypoint.database.repository.BudgetRepository
import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import br.com.nomar.controlai.domain.expense_split.entity.SplitExpense
import br.com.nomar.controlai.domain.expense_split.gateway.FindMonthSplitExpensesGateway
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Component
import java.time.YearMonth

// Reads exactly the rows behind the budget's "actual" total (GetBudgetSummaryProvider), one per
// installment, so the settlement always adds up to the month shown on the home screen
@Component
class FindMonthSplitExpensesProvider(
    private val budgetRepository: BudgetRepository,
    private val budgetPeriodResolver: BudgetPeriodResolver,
    private val namedParameterJdbcTemplate: NamedParameterJdbcTemplate,
) : FindMonthSplitExpensesGateway {

    override fun execute(groupId: Long, yearMonth: YearMonth): Result<List<SplitExpense>> {
        return runCatching {
            val budget = budgetRepository.findByYearMonthAndGroupId(yearMonth.toString(), groupId)
                .orElseThrow { NoSuchElementException("Budget not found: $yearMonth") }
            budgetPeriodResolver.ensurePaymentPeriodsSynced(budget, yearMonth, groupId)
            queryExpenses(budget.id!!, yearMonth)
        }
    }

    private fun queryExpenses(budgetId: Long, yearMonth: YearMonth): List<SplitExpense> =
        namedParameterJdbcTemplate.query(
            """
            SELECT ${BudgetPeriodSqlSupport.AMOUNT_EXPRESSION} AS amount, pn.responsible_user_id, pm.payer_user_id
            FROM payment_notifications pn
            INNER JOIN budget_payment_periods bpp
                ON pn.payment_method_id = bpp.payment_method_id
                AND bpp.budget_id = :budgetId
            JOIN payment_methods pm ON pn.payment_method_id = pm.id
            ${BudgetPeriodSqlSupport.INSTALLMENTS_JOIN}
            WHERE pn.deleted_at IS NULL
              AND pn.cancelled_at IS NULL
              AND pm.deleted_at IS NULL
              AND ${BudgetPeriodSqlSupport.PERIOD_MATCH_PREDICATE}
            """.trimIndent(),
            mapOf("budgetId" to budgetId, "yearMonth" to yearMonth.toString()),
        ) { rs, _ ->
            SplitExpense(
                amount = rs.getBigDecimal("amount"),
                responsible = Responsible.fromUserId(rs.getObject("responsible_user_id", Long::class.javaObjectType)),
                payerUserId = rs.getObject("payer_user_id", Long::class.javaObjectType),
            )
        }
}
