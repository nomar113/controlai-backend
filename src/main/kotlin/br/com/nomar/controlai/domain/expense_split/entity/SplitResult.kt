package br.com.nomar.controlai.domain.expense_split.entity

import java.math.BigDecimal

data class MemberShare(
    val userId: Long,
    val name: String,
    val percentage: BigDecimal,
    val isOldest: Boolean,
)

// One installment due in the month. payerUserId null = the oldest member pays the bill.
data class SplitExpense(
    val amount: BigDecimal,
    val responsible: Responsible,
    val payerUserId: Long?,
)

data class MemberBalance(
    val userId: Long,
    val name: String,
    val percentage: BigDecimal,
    val individual: BigDecimal,
    val sharedPart: BigDecimal,
    val owed: BigDecimal,
    val paid: BigDecimal,
    // paid - owed: positive has money to receive, negative has to pay
    val balance: BigDecimal,
)

data class Transfer(val fromUserId: Long, val toUserId: Long, val amount: BigDecimal)

data class SplitResult(
    val total: BigDecimal,
    val totalShared: BigDecimal,
    val balances: List<MemberBalance>,
    val transfers: List<Transfer>,
)
