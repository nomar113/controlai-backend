package br.com.nomar.controlai.domain.expense_split.entity

import java.time.YearMonth

data class MonthlySplit(val month: YearMonth, val result: SplitResult, val ruleIsDefault: Boolean)
