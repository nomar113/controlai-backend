package br.com.nomar.controlai.application.expense_split.entrypoint.rest

import br.com.nomar.controlai.application.expense_split.entrypoint.rest.response.ResponsibleResponse
import br.com.nomar.controlai.domain.expense_split.usecase.GetGroupSplitUseCase
import org.springframework.stereotype.Component

// Fills the member's name in the responses. Names always come from users, never from a copy.
@Component
class ResponsibleNames(private val getGroupSplitUseCase: GetGroupSplitUseCase) {

    // One resolver per response: the members are loaded at most once, and only if there is a name to fill
    fun resolver(): (ResponsibleResponse) -> ResponsibleResponse {
        val namesById by lazy { getGroupSplitUseCase.execute().getOrThrow().shares.associate { it.userId to it.name } }
        return { responsible -> if (responsible.userId == null) responsible else responsible.copy(name = namesById[responsible.userId]) }
    }
}
