package br.com.nomar.controlai.domain.payment_methods.entity

import java.time.LocalDateTime

class PaymentMethod(
    val id: Long? = null,
    val name: String,
    val type: PaymentMethodType,
    val holderId: Long,
    val holder: Holder? = null,
    val brand: String? = null,
    val subCards: List<SubCard> = emptyList(),
    // null = new purchases of this card start as shared
    val defaultResponsibleUserId: Long? = null,
    // null = the oldest member of the group pays the bill
    val payerUserId: Long? = null,
    val deletedAt: LocalDateTime? = null,
    val createdAt: LocalDateTime? = null,
    val updatedAt: LocalDateTime? = null,
)
