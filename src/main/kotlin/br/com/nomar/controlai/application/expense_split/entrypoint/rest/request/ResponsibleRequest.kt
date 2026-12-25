package br.com.nomar.controlai.application.expense_split.entrypoint.rest.request

import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import com.fasterxml.jackson.annotation.JsonIgnore
import jakarta.validation.constraints.AssertTrue

enum class ResponsibleType { SHARED, MEMBER }

// The explicit type keeps an empty body or a stray null from meaning "shared"
data class ResponsibleRequest(
    val type: ResponsibleType,
    val userId: Long? = null,
) {
    @get:JsonIgnore
    @get:AssertTrue(message = "userId is required for MEMBER and not allowed for SHARED")
    val isConsistent: Boolean get() = (type == ResponsibleType.MEMBER) == (userId != null)

    fun toResponsible(): Responsible = Responsible.fromUserId(userId)
}
