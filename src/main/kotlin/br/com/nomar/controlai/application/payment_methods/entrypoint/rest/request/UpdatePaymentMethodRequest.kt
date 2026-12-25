package br.com.nomar.controlai.application.payment_methods.entrypoint.rest.request

import br.com.nomar.controlai.application.expense_split.entrypoint.rest.request.ResponsibleRequest
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull

data class UpdatePaymentMethodRequest(
    @field:NotBlank
    val name: String,
    @field:NotBlank
    val type: String,
    @field:NotNull
    val holderId: Long,
    val brand: String? = null,
    // Absent = keeps the current value (app versions without expense split do not send it)
    @field:Valid
    val defaultResponsible: ResponsibleRequest? = null,
    val payerUserId: Long? = null,
)
