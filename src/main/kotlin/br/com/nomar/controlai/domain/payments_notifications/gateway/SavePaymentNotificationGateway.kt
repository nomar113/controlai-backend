package br.com.nomar.controlai.domain.payments_notifications.gateway

import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import br.com.nomar.controlai.application.payments_notification.entrypoint.database.model.PaymentNotification

fun interface SavePaymentNotificationGateway {
    // explicitResponsible null = not informed: the card's default applies
    fun execute(
        paymentNotification: PaymentNotification,
        explicitResponsible: Responsible?,
    ): Result<PaymentNotification>
}
