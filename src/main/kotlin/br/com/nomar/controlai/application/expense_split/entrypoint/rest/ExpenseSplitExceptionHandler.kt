package br.com.nomar.controlai.application.expense_split.entrypoint.rest

import br.com.nomar.controlai.application.expense_split.entrypoint.rest.response.ExpenseSplitRejectedResponse
import br.com.nomar.controlai.domain.expense_split.exception.ExpenseSplitRejectedException
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

// Purchases, cards and groups all validate the responsible member; one handler keeps the same
// 422 body everywhere (ResponseStatusException reasons are not exposed to the app)
@RestControllerAdvice
class ExpenseSplitExceptionHandler {

    @ExceptionHandler(ExpenseSplitRejectedException::class)
    fun handle(ex: ExpenseSplitRejectedException): ResponseEntity<ExpenseSplitRejectedResponse> =
        ResponseEntity.unprocessableEntity().body(ExpenseSplitRejectedResponse(ex.message, ex.reason.name))
}
