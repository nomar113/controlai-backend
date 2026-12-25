package br.com.nomar.controlai.application.expense_split.application

import br.com.nomar.controlai.domain.expense_split.entity.PurchaseRef
import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import br.com.nomar.controlai.domain.expense_split.gateway.UpdatePurchaseResponsibleGateway
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

@Component
class UpdatePurchaseResponsibleProvider(
    private val jdbcTemplate: JdbcTemplate,
    private val transactionTemplate: TransactionTemplate,
) : UpdatePurchaseResponsibleGateway {

    // A notification and its associated NFC-e are the same purchase, so both change together
    override fun execute(groupId: Long, purchase: PurchaseRef, responsible: Responsible): Result<Unit> {
        return runCatching {
            transactionTemplate.executeWithoutResult {
                when (purchase) {
                    is PurchaseRef.Notification -> updateNotification(groupId, purchase, responsible.toUserId())
                    is PurchaseRef.Invoice -> updateInvoice(groupId, purchase, responsible.toUserId())
                }
            }
        }
    }

    private fun updateNotification(groupId: Long, notification: PurchaseRef.Notification, userId: Long?) {
        requireFound(notification, jdbcTemplate.update("$UPDATE_NOTIFICATION AND id = ?", userId, groupId, notification.id))
        jdbcTemplate.update(
            "$UPDATE_INVOICE AND id IN (SELECT purchase_invoice_id FROM payment_notifications WHERE id = ?)",
            userId, groupId, notification.id,
        )
    }

    private fun updateInvoice(groupId: Long, invoice: PurchaseRef.Invoice, userId: Long?) {
        requireFound(invoice, jdbcTemplate.update("$UPDATE_INVOICE AND id = ?", userId, groupId, invoice.id))
        jdbcTemplate.update("$UPDATE_NOTIFICATION AND purchase_invoice_id = ?", userId, groupId, invoice.id)
    }

    // The driver reports matched rows, so choosing the same responsible again is not "not found"
    private fun requireFound(purchase: PurchaseRef, matchedRows: Int) {
        if (matchedRows == 0) throw NoSuchElementException("Purchase not found: $purchase")
    }

    companion object {
        private const val UPDATE_NOTIFICATION =
            "UPDATE payment_notifications SET responsible_user_id = ? WHERE group_id = ? AND deleted_at IS NULL"
        private const val UPDATE_INVOICE =
            "UPDATE purchase_invoices SET responsible_user_id = ? WHERE group_id = ? AND deleted_at IS NULL"
    }
}
