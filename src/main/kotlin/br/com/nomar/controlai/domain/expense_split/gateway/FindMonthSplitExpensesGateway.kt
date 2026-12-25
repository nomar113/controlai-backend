package br.com.nomar.controlai.domain.expense_split.gateway

import br.com.nomar.controlai.domain.expense_split.entity.SplitExpense
import java.time.YearMonth

// Failure: NoSuchElementException when the month has no budget
fun interface FindMonthSplitExpensesGateway {
    fun execute(groupId: Long, yearMonth: YearMonth): Result<List<SplitExpense>>
}
