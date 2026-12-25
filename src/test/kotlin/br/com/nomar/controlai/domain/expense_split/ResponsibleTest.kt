package br.com.nomar.controlai.domain.expense_split

import br.com.nomar.controlai.domain.expense_split.entity.Responsible
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ResponsibleTest {

    @Test
    fun `null in the database is shared, and shared is stored as null`() {
        assertEquals(Responsible.Shared, Responsible.fromUserId(null))
        assertNull(Responsible.Shared.toUserId())
    }

    @Test
    fun `a member survives the round trip`() {
        assertEquals(Responsible.Member(12), Responsible.fromUserId(12))
        assertEquals(12, Responsible.fromUserId(12).toUserId())
    }
}
