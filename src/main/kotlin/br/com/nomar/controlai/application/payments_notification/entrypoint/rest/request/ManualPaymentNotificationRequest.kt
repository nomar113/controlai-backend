package br.com.nomar.controlai.application.payments_notification.entrypoint.rest.request

import br.com.nomar.controlai.application.expense_split.entrypoint.rest.request.ResponsibleRequest
import com.fasterxml.jackson.databind.annotation.JsonDeserialize
import jakarta.validation.Valid
import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.Instant

data class InstallmentOverride(
    val installmentNumber: Int,
    val amount: BigDecimal,
)

data class ManualPaymentNotificationRequest(
    @field:NotBlank
    val merchantName: String,

    // Negative amounts are allowed to register card refunds/chargebacks (estorno).
    @field:NotNull
    val amount: BigDecimal,

    @field:NotNull
    @field:JsonDeserialize(using = PurchasedAtDeserializer::class)
    val purchasedAt: Instant,

    @field:NotNull
    val paymentMethodId: Long,

    val subCardId: Long? = null,

    @field:Size(min = 4, max = 4)
    val cardLastDigits: String? = null,

    val categoryId: Long? = null,

    @field:Min(1)
    val numberOfInstallments: Int = 1,

    @field:Min(1)
    val currentInstallmentNumber: Int? = null,

    val installments: List<InstallmentOverride>? = null,

    // Absent = the card's default responsible
    @field:Valid
    val responsible: ResponsibleRequest? = null,
) {
    @get:AssertTrue(message = "amount must not be zero")
    val amountIsNonZero: Boolean
        get() = amount.compareTo(BigDecimal.ZERO) != 0
}
