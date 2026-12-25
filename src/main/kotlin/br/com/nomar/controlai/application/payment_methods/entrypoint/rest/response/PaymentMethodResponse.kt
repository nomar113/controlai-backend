package br.com.nomar.controlai.application.payment_methods.entrypoint.rest.response

import br.com.nomar.controlai.application.expense_split.entrypoint.rest.response.ResponsibleResponse
import br.com.nomar.controlai.domain.expense_split.entity.GroupSplit
import br.com.nomar.controlai.domain.payment_methods.entity.PaymentMethod

data class PaymentMethodResponse(
    val id: Long?,
    val name: String,
    val type: String,
    val holder: HolderResponse?,
    val brand: String?,
    val subCards: List<SubCardResponse>,
    val defaultResponsible: ResponsibleResponse,
    val payerUserId: Long?,
    // Who actually pays: payerUserId, or the oldest member when there is none
    val resolvedPayerUserId: Long,
) {
    companion object {
        fun from(pm: PaymentMethod, split: GroupSplit) = PaymentMethodResponse(
            id = pm.id,
            name = pm.name,
            type = pm.type.name,
            holder = pm.holder?.let { HolderResponse.from(it) },
            brand = pm.brand,
            subCards = pm.subCards.map(SubCardResponse::from),
            defaultResponsible = ResponsibleResponse.from(pm.defaultResponsibleUserId)
                .copy(name = split.shares.find { it.userId == pm.defaultResponsibleUserId }?.name),
            payerUserId = pm.payerUserId,
            resolvedPayerUserId = split.resolvePayer(pm.payerUserId),
        )
    }
}
