package br.com.nomar.controlai.application.expense_split.entrypoint.rest.request

import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

// Query param `responsible=SHARED|<userId>` of the purchase lists; absent = every purchase
object ResponsibleFilter {
    fun parse(value: String?): Responsible? = when (value) {
        null -> null
        ResponsibleType.SHARED.name -> Responsible.Shared
        else -> value.toLongOrNull()?.let(Responsible::Member)
            ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid responsible. Expected SHARED or a user id")
    }
}
