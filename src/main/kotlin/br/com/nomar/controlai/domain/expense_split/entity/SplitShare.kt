package br.com.nomar.controlai.domain.expense_split.entity

import java.math.BigDecimal

// A member's percentage of the group's shared expenses
data class SplitShare(val userId: Long, val percentage: BigDecimal)
