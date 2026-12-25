package br.com.nomar.controlai.domain.expense_split.entity

import java.math.BigDecimal

data class ResponsibleAmount(val responsible: Responsible, val amount: BigDecimal)
