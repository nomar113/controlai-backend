package br.com.nomar.controlai.application.purchases_invoices.entrypoint.database.model

import br.com.nomar.controlai.domain.purchases_invoices.entity.InvoiceStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.SQLRestriction
import org.hibernate.annotations.UpdateTimestamp
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime

@Entity
@Table(name = "purchase_invoices")
@SQLRestriction("deleted_at IS NULL")
data class PurchaseInvoiceModel (
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(name = "group_id", nullable = false)
    val groupId: Long = 0,

    @Column(name = "date")
    val date: Instant,

    @Column(name = "merchant_name")
    val merchantName: String?,

    @Column(name = "merchant_address")
    val merchantAddress: String?,

    @Column(name = "cnpj", length = 18)
    val cnpj: String?,

    @Column(name = "total_items")
    val totalItems: Int?,

    @Column(name = "invoice_url", length = 1024)
    val invoiceUrl: String?,

    @Column(name = "access_key", length = 44)
    val accessKey: String?,

    @Column(name = "subtotal", precision = 10, scale = 2)
    val subtotal: BigDecimal?,

    @Column(name = "total", precision = 10, scale = 2)
    val total: BigDecimal?,

    @Column(name = "taxes", precision = 10, scale = 2)
    val taxes: BigDecimal?,

    @Column(name = "discount", precision = 10, scale = 2)
    val discount: BigDecimal?,

    @Column(name = "category_id")
    val categoryId: Long? = null,

    @Column(name = "description")
    val description: String? = null,

    @Column(name = "cancelled_at")
    val cancelledAt: LocalDateTime? = null,

    @Column(name = "deleted_at")
    val deletedAt: LocalDateTime? = null,

    // For a PENDING invoice, date is the scan time and the merchant/value columns stay null.
    // The generated column active_access_key (V44) is intentionally not mapped: MySQL computes it.
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    val status: InvoiceStatus = InvoiceStatus.PROCESSED,

    // Failed reads of a PENDING invoice; last_read_failure holds the reason code of the last one
    @Column(name = "read_attempts", nullable = false)
    val readAttempts: Int = 0,

    @Column(name = "last_read_failure", length = 40)
    val lastReadFailure: String? = null,

    @Column(name = "processed_at")
    val processedAt: Instant? = null,

    // Null = shared by the group (see Responsible)
    @Column(name = "responsible_user_id")
    val responsibleUserId: Long? = null,

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: LocalDateTime? = LocalDateTime.now(),

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime? = LocalDateTime.now()
)