package br.com.nomar.controlai.application.purchases_invoices.entrypoint.rest.response

import br.com.nomar.controlai.application.expense_split.entrypoint.rest.response.ResponsibleResponse
import br.com.nomar.controlai.application.payments_notification.entrypoint.database.model.PaymentNotification
import br.com.nomar.controlai.application.purchases_invoices.entrypoint.database.model.PurchaseInvoiceModel
import br.com.nomar.controlai.application.purchases_invoices.entrypoint.database.model.PurchaseItemModel
import br.com.nomar.controlai.application.purchases_invoices.entrypoint.database.model.PurchasePaymentModel
import br.com.nomar.controlai.domain.purchases_invoices.entity.InvoiceStatus
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset

data class PurchaseInvoiceDetailResponse(
    val id: Long,
    val date: Instant,
    val merchantName: String?,
    val merchantAddress: String?,
    val cnpj: String?,
    val totalItems: Int?,
    val invoiceUrl: String?,
    val accessKey: String?,
    val subtotal: BigDecimal?,
    val total: BigDecimal?,
    val taxes: BigDecimal?,
    val discount: BigDecimal?,
    val description: String?,
    val cancelledAt: Instant?,
    val status: InvoiceStatus,
    val isNew: Boolean,
    val readFailureReason: String?,
    val items: List<PurchaseItemResponse>,
    val payments: List<PurchasePaymentResponse>,
    val associatedPayment: AssociatedPaymentResponse?,
    val responsible: ResponsibleResponse = ResponsibleResponse.from(null),
) {
    companion object {
        fun from(
            invoice: PurchaseInvoiceModel,
            items: List<PurchaseItemModel>,
            payments: List<PurchasePaymentModel>,
            associatedPayment: PaymentNotification? = null,
            isNew: Boolean = false,
        ) = PurchaseInvoiceDetailResponse(
            id = invoice.id!!,
            date = invoice.date,
            merchantName = invoice.merchantName,
            merchantAddress = invoice.merchantAddress,
            cnpj = invoice.cnpj,
            totalItems = invoice.totalItems,
            invoiceUrl = invoice.invoiceUrl,
            accessKey = invoice.accessKey,
            subtotal = invoice.subtotal,
            total = invoice.total,
            taxes = invoice.taxes,
            discount = invoice.discount,
            description = invoice.description,
            // PurchaseInvoiceModel.cancelledAt is still LocalDateTime (task 2.0 didn't cover it), but
            // CancelPurchaseInvoiceProvider pins it to LocalDateTime.now(ZoneOffset.UTC) at write time,
            // so its wall-clock value is already the UTC instant.
            cancelledAt = invoice.cancelledAt?.atZone(ZoneOffset.UTC)?.toInstant(),
            status = invoice.status,
            isNew = isNew,
            readFailureReason = invoice.lastReadFailure.takeIf { invoice.status == InvoiceStatus.READ_FAILED },
            items = items.map(PurchaseItemResponse::from),
            payments = payments.map(PurchasePaymentResponse::from),
            associatedPayment = associatedPayment?.let(AssociatedPaymentResponse::from),
            responsible = ResponsibleResponse.from(invoice.responsibleUserId),
        )
    }
}

data class AssociatedPaymentResponse(
    val id: Long,
    val merchantName: String,
    val amount: BigDecimal,
    val purchasedAt: Instant,
    val cardLastDigits: String?,
) {
    companion object {
        fun from(notification: PaymentNotification) = AssociatedPaymentResponse(
            id = notification.id,
            merchantName = notification.merchantName,
            amount = notification.amount,
            purchasedAt = notification.purchasedAt,
            cardLastDigits = notification.cardLastDigits,
        )
    }
}

data class PurchaseItemResponse(
    val id: Long,
    val productName: String,
    val code: String,
    val quantity: BigDecimal,
    val unit: String,
    val unitPrice: BigDecimal,
    val totalPrice: BigDecimal,
) {
    companion object {
        fun from(item: PurchaseItemModel) = PurchaseItemResponse(
            id = item.id!!,
            productName = item.productName,
            code = item.code,
            quantity = item.quantity,
            unit = item.unit,
            unitPrice = item.unitPrice,
            totalPrice = item.totalPrice,
        )
    }
}

data class PurchasePaymentResponse(
    val id: Long,
    val type: String,
    val value: BigDecimal,
) {
    companion object {
        fun from(payment: PurchasePaymentModel) = PurchasePaymentResponse(
            id = payment.id!!,
            type = payment.type,
            value = payment.value,
        )
    }
}
