package br.com.nomar.controlai.domain.expense_split.gateway

import br.com.nomar.controlai.domain.expense_split.entity.PurchaseRef
import br.com.nomar.controlai.domain.expense_split.entity.Responsible

// Failure: NoSuchElementException when the purchase is not in the group
fun interface UpdatePurchaseResponsibleGateway {
    fun execute(groupId: Long, purchase: PurchaseRef, responsible: Responsible): Result<Unit>
}
