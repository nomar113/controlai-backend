package br.com.nomar.controlai.domain.expense_split.entity

sealed interface PurchaseRef {
    val id: Long

    data class Notification(override val id: Long) : PurchaseRef
    data class Invoice(override val id: Long) : PurchaseRef
}
