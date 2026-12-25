package br.com.nomar.controlai.domain.expense_split.usecase

import br.com.nomar.controlai.domain.auth.RequestContext
import br.com.nomar.controlai.domain.expense_split.entity.PurchaseRef
import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import br.com.nomar.controlai.domain.expense_split.gateway.UpdatePurchaseResponsibleGateway
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component

@Component
class UpdatePurchaseResponsibleUseCase(
    private val requireGroupMemberUseCase: RequireGroupMemberUseCase,
    private val updatePurchaseResponsibleGateway: UpdatePurchaseResponsibleGateway,
    private val requestContext: RequestContext,
    private val meterRegistry: MeterRegistry,
) {
    fun execute(purchase: PurchaseRef, responsible: Responsible): Result<Unit> {
        return runCatching {
            requireGroupMemberUseCase.execute(responsible.toUserId()).getOrThrow()
            updatePurchaseResponsibleGateway.execute(requestContext.groupId, purchase, responsible).getOrThrow()
            meterRegistry.counter(METRIC_NAME, "origin", originOf(purchase)).increment()
        }
    }

    private fun originOf(purchase: PurchaseRef) = when (purchase) {
        is PurchaseRef.Notification -> "notification"
        is PurchaseRef.Invoice -> "invoice"
    }

    companion object {
        const val METRIC_NAME = "controlai.expense_split.responsible_changed"
    }
}
