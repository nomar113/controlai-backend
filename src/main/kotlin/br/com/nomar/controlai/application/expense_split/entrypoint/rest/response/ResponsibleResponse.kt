package br.com.nomar.controlai.application.expense_split.entrypoint.rest.response

import br.com.nomar.controlai.application.expense_split.entrypoint.rest.request.ResponsibleType
import com.fasterxml.jackson.annotation.JsonInclude

@JsonInclude(JsonInclude.Include.NON_NULL)
data class ResponsibleResponse(
    val type: ResponsibleType,
    val userId: Long? = null,
    val name: String? = null,
) {
    companion object {
        fun from(userId: Long?) = ResponsibleResponse(
            type = if (userId == null) ResponsibleType.SHARED else ResponsibleType.MEMBER,
            userId = userId,
        )
    }
}
