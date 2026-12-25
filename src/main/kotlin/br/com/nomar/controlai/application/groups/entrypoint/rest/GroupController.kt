package br.com.nomar.controlai.application.groups.entrypoint.rest

import br.com.nomar.controlai.application.groups.entrypoint.rest.request.UpdateSplitRuleRequest
import br.com.nomar.controlai.application.groups.entrypoint.rest.response.GroupMembersResponse
import br.com.nomar.controlai.domain.expense_split.usecase.GetGroupSplitUseCase
import br.com.nomar.controlai.domain.expense_split.usecase.UpdateSplitRuleUseCase
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/groups")
class GroupController(
    private val getGroupSplitUseCase: GetGroupSplitUseCase,
    private val updateSplitRuleUseCase: UpdateSplitRuleUseCase,
) {

    @GetMapping("/members")
    fun listMembers(): GroupMembersResponse =
        getGroupSplitUseCase.execute().map(GroupMembersResponse::from).getOrThrow()

    @PutMapping("/split-rule")
    fun updateSplitRule(@RequestBody request: UpdateSplitRuleRequest): GroupMembersResponse =
        updateSplitRuleUseCase.execute(request.toShares()).map(GroupMembersResponse::from).getOrThrow()
}
