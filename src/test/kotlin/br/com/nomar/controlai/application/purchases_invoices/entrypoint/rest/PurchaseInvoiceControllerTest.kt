package br.com.nomar.controlai.application.purchases_invoices.entrypoint.rest

import br.com.nomar.controlai.application.expense_split.entrypoint.rest.ResponsibleNames
import br.com.nomar.controlai.domain.expense_split.gateway.FindGroupSplitGateway
import br.com.nomar.controlai.domain.expense_split.usecase.GetGroupSplitUseCase
import br.com.nomar.controlai.domain.expense_split.usecase.RequireGroupMemberUseCase
import br.com.nomar.controlai.domain.expense_split.usecase.UpdatePurchaseResponsibleUseCase
import br.com.nomar.controlai.application.payments_notification.entrypoint.database.repository.PaymentNotificationRepository
import br.com.nomar.controlai.application.purchases_invoices.entrypoint.database.repository.PurchaseInvoiceRepository
import br.com.nomar.controlai.application.purchases_invoices.entrypoint.database.repository.PurchaseItemRepository
import br.com.nomar.controlai.application.purchases_invoices.entrypoint.database.repository.PurchasePaymentRepository
import br.com.nomar.controlai.application.purchases_invoices.entrypoint.database.repository.PurchaseRepository
import br.com.nomar.controlai.domain.purchases_invoices.entity.InvoiceStatus
import br.com.nomar.controlai.domain.purchases_invoices.entity.Purchase
import br.com.nomar.controlai.domain.purchases_invoices.gateway.AssociateInvoiceGateway
import br.com.nomar.controlai.domain.purchases_invoices.gateway.CancelPurchaseInvoiceGateway
import br.com.nomar.controlai.domain.purchases_invoices.gateway.DeactivatePurchaseInvoiceGateway
import br.com.nomar.controlai.domain.purchases_invoices.gateway.DisassociateInvoiceGateway
import br.com.nomar.controlai.domain.purchases_invoices.gateway.ListPurchasesGateway
import br.com.nomar.controlai.domain.purchases_invoices.gateway.RegisterPendingInvoiceGateway
import br.com.nomar.controlai.domain.purchases_invoices.gateway.SearchNotificationsGateway
import br.com.nomar.controlai.domain.auth.RequestContext
import br.com.nomar.controlai.domain.purchases_invoices.usecase.AssociateInvoiceUseCase
import br.com.nomar.controlai.domain.purchases_invoices.usecase.CancelPurchaseInvoiceUseCase
import br.com.nomar.controlai.domain.purchases_invoices.usecase.DeactivatePurchaseInvoiceUseCase
import br.com.nomar.controlai.domain.purchases_invoices.usecase.DisassociateInvoiceUseCase
import br.com.nomar.controlai.domain.purchases_invoices.usecase.ListPurchasesUseCase
import br.com.nomar.controlai.domain.purchases_invoices.usecase.RegisterPendingInvoiceUseCase
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import br.com.nomar.controlai.domain.purchases_invoices.usecase.SearchNotificationsUseCase
import br.com.nomar.controlai.domain.purchases_invoices.gateway.DismissProcessedInvoicesNoticeGateway
import br.com.nomar.controlai.domain.purchases_invoices.gateway.GetProcessedInvoicesNoticeGateway
import br.com.nomar.controlai.domain.purchases_invoices.gateway.MarkInvoiceViewedGateway
import br.com.nomar.controlai.domain.purchases_invoices.gateway.RetryInvoiceReadGateway
import br.com.nomar.controlai.domain.purchases_invoices.usecase.DismissProcessedInvoicesNoticeUseCase
import br.com.nomar.controlai.domain.purchases_invoices.usecase.GetProcessedInvoicesNoticeUseCase
import br.com.nomar.controlai.domain.purchases_invoices.usecase.MarkInvoiceViewedUseCase
import br.com.nomar.controlai.domain.purchases_invoices.usecase.RetryInvoiceReadUseCase
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDateTime

@Suppress("UNCHECKED_CAST")
private fun <T> stubOf(iface: Class<T>): T =
    Proxy.newProxyInstance(iface.classLoader, arrayOf(iface)) { _, _, _ ->
        throw UnsupportedOperationException("stub")
    } as T

class PurchaseInvoiceControllerTest {

    @Test
    fun `should list purchases`() {
        val purchases = listOf(
            Purchase(
                id = 1L,
                date = LocalDateTime.of(2026, 3, 1, 10, 30, 0),
                merchantName = "Mercado A",
                totalItems = 2,
                total = BigDecimal("100.00"),
                status = InvoiceStatus.PROCESSED,
            ),
            Purchase(
                id = 2L,
                date = LocalDateTime.of(2026, 2, 28, 9, 30, 0),
                merchantName = "Mercado B",
                totalItems = null,
                total = BigDecimal("50.00"),
                status = InvoiceStatus.PROCESSED,
            ),
        )

        val listPurchasesUseCase = ListPurchasesUseCase(
            ListPurchasesGateway { Result.success(purchases) }
        )
        val deactivatePurchaseInvoiceUseCase = DeactivatePurchaseInvoiceUseCase(
            DeactivatePurchaseInvoiceGateway { Result.success(Unit) }
        )
        val cancelPurchaseInvoiceUseCase = CancelPurchaseInvoiceUseCase(
            CancelPurchaseInvoiceGateway { Result.success(Unit) }
        )
        val associateInvoiceUseCase = AssociateInvoiceUseCase(
            AssociateInvoiceGateway { _, _ -> Result.failure(UnsupportedOperationException("stub")) }
        )
        val disassociateInvoiceUseCase = DisassociateInvoiceUseCase(
            DisassociateInvoiceGateway { Result.success(Unit) }
        )
        val searchNotificationsUseCase = SearchNotificationsUseCase(
            SearchNotificationsGateway { _, _, _, _ -> Result.success(emptyList()) }
        )
        val requestContext = object : RequestContext { override val userId = 1L; override val groupId = 1L; override val email = "test@example.com" }
        val groupSplit = FindGroupSplitGateway { Result.failure(UnsupportedOperationException("stub")) }
        val requireGroupMemberUseCase = RequireGroupMemberUseCase(groupSplit, requestContext)
        val controller = PurchaseInvoiceController(
            requireGroupMemberUseCase = requireGroupMemberUseCase,
            updatePurchaseResponsibleUseCase = UpdatePurchaseResponsibleUseCase(
                requireGroupMemberUseCase, { _, _, _ -> Result.success(Unit) }, requestContext, SimpleMeterRegistry(),
            ),
            responsibleNames = ResponsibleNames(GetGroupSplitUseCase(groupSplit, requestContext)),
            registerPendingInvoiceUseCase = RegisterPendingInvoiceUseCase(
                stubOf(RegisterPendingInvoiceGateway::class.java), requestContext, SimpleMeterRegistry(), Clock.systemUTC(),
            ),
            cancelPurchaseInvoiceUseCase = cancelPurchaseInvoiceUseCase,
            deactivatePurchaseInvoiceUseCase = deactivatePurchaseInvoiceUseCase,
            listPurchasesUseCase = listPurchasesUseCase,
            associateInvoiceUseCase = associateInvoiceUseCase,
            disassociateInvoiceUseCase = disassociateInvoiceUseCase,
            searchNotificationsUseCase = searchNotificationsUseCase,
            getProcessedInvoicesNoticeUseCase = GetProcessedInvoicesNoticeUseCase(GetProcessedInvoicesNoticeGateway { Result.success(0) }),
            dismissProcessedInvoicesNoticeUseCase = DismissProcessedInvoicesNoticeUseCase(DismissProcessedInvoicesNoticeGateway { Result.success(Unit) }),
            markInvoiceViewedUseCase = MarkInvoiceViewedUseCase(MarkInvoiceViewedGateway { Result.success(Unit) }),
            retryInvoiceReadUseCase = RetryInvoiceReadUseCase(RetryInvoiceReadGateway { Result.success(Unit) }),
            purchaseRepository = stubOf(PurchaseRepository::class.java),
            purchaseInvoiceRepository = stubOf(PurchaseInvoiceRepository::class.java),
            purchaseItemRepository = stubOf(PurchaseItemRepository::class.java),
            purchasePaymentRepository = stubOf(PurchasePaymentRepository::class.java),
            paymentNotificationRepository = stubOf(PaymentNotificationRepository::class.java),
            requestContext = requestContext,
        )

        val result = controller.listPurchases()

        assertEquals(2, result.size)
        assertEquals("Mercado A", result[0].merchantName)
        assertEquals("Mercado B", result[1].merchantName)
        assertEquals(2, result[0].totalItems)
        assertEquals(null, result[1].totalItems)
    }
}
