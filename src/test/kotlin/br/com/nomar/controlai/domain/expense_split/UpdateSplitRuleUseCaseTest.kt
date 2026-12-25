package br.com.nomar.controlai.domain.expense_split

import br.com.nomar.controlai.domain.auth.RequestContext
import br.com.nomar.controlai.domain.expense_split.entity.GroupSplit
import br.com.nomar.controlai.domain.expense_split.entity.GroupSplitMember
import br.com.nomar.controlai.domain.expense_split.entity.MemberShare
import br.com.nomar.controlai.domain.expense_split.entity.SplitShare
import br.com.nomar.controlai.domain.expense_split.exception.ExpenseSplitRejectedException
import br.com.nomar.controlai.domain.expense_split.exception.ExpenseSplitRejectedException.Reason
import br.com.nomar.controlai.domain.expense_split.usecase.UpdateSplitRuleUseCase
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateSplitRuleUseCaseTest {

    private var saved: List<SplitShare>? = null
    private val group = GroupSplit(
        listOf(1L, 2L).map { GroupSplitMember(MemberShare(it, "M", BigDecimal("50.00"), it == 1L), Instant.EPOCH) },
        ruleIsDefault = true,
    )
    private val useCase = UpdateSplitRuleUseCase(
        findGroupSplitGateway = { Result.success(group) },
        saveSplitRuleGateway = { _, shares -> saved = shares; Result.success(Unit) },
        requestContext = object : RequestContext {
            override val userId = 1L
            override val groupId = 10L
            override val email = "a@b.c"
        },
    )

    private fun shares(vararg values: Pair<Long, String>) = values.map { (id, pct) -> SplitShare(id, BigDecimal(pct)) }

    private fun assertRejected(reason: Reason, shares: List<SplitShare>) {
        val ex = assertIs<ExpenseSplitRejectedException>(useCase.execute(shares).exceptionOrNull())
        assertEquals(reason, ex.reason)
        assertNull(saved)
    }

    @Test
    fun `saves one share per member adding up to 100`() {
        assertTrue(useCase.execute(shares(1L to "66.67", 2L to "33.33")).isSuccess)
        assertEquals(shares(1L to "66.67", 2L to "33.33"), saved)
    }

    @Test
    fun `one member may take everything`() {
        assertTrue(useCase.execute(shares(1L to "100", 2L to "0")).isSuccess)
    }

    @Test
    fun `rejects a sum other than 100`() = assertRejected(Reason.INVALID_SPLIT_RULE, shares(1L to "60", 2L to "39.99"))

    @Test
    fun `rejects more than two decimal places`() = assertRejected(Reason.INVALID_SPLIT_RULE, shares(1L to "33.333", 2L to "66.667"))

    @Test
    fun `rejects a negative percentage`() = assertRejected(Reason.INVALID_SPLIT_RULE, shares(1L to "110", 2L to "-10"))

    @Test
    fun `rejects a missing or repeated member`() {
        assertRejected(Reason.INVALID_SPLIT_RULE, shares(1L to "100"))
        assertRejected(Reason.INVALID_SPLIT_RULE, shares(1L to "50", 1L to "50"))
    }

    @Test
    fun `rejects someone from outside the group`() = assertRejected(Reason.NOT_A_GROUP_MEMBER, shares(1L to "50", 99L to "50"))
}
