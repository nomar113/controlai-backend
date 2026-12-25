package br.com.nomar.controlai.application.groups

import br.com.nomar.controlai.config.TestCouple
import br.com.nomar.controlai.domain.expense_split.gateway.FindGroupSplitGateway
import br.com.nomar.controlai.domain.groups.gateway.TransferMemberGateway
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@SpringBootTest
@AutoConfigureMockMvc
class GroupSplitIntegrationTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate
    @Autowired private lateinit var couple: TestCouple
    @Autowired private lateinit var findGroupSplitGateway: FindGroupSplitGateway
    @Autowired private lateinit var transferMemberGateway: TransferMemberGateway

    private var groupId = 0L
    private lateinit var ramon: TestCouple.Member
    private lateinit var aline: TestCouple.Member

    @BeforeEach
    fun setUp() {
        couple.clean()
        groupId = couple.createGroup()
        ramon = couple.addMember(groupId, "Ramon")
        aline = couple.addMember(groupId, "Aline")
    }

    @AfterEach
    fun tearDown() = couple.clean()

    private fun putRule(body: String) =
        mockMvc.perform(couple.request(put("/groups/split-rule"), ramon).contentType(MediaType.APPLICATION_JSON).content(body))

    private fun rule(vararg shares: Pair<Long, String>) =
        shares.joinToString(",", """{"shares":[""", "]}") { (id, pct) -> """{"userId":$id,"percentage":$pct}""" }

    private fun percentages() = findGroupSplitGateway.execute(groupId).getOrThrow().shares.associate { it.userId to it.percentage.toString() }

    @Test
    fun `GET members lists the oldest first with equal parts while there is no saved rule`() {
        mockMvc.perform(couple.request(get("/groups/members"), aline))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.splitRuleIsDefault").value(true))
            .andExpect(jsonPath("$.members.length()").value(2))
            .andExpect(jsonPath("$.members[0].userId").value(ramon.id))
            .andExpect(jsonPath("$.members[0].name").value("Ramon"))
            .andExpect(jsonPath("$.members[0].isOldest").value(true))
            .andExpect(jsonPath("$.members[0].sharePercentage").value(50.0))
            .andExpect(jsonPath("$.members[0].joinedAt").isNotEmpty)
            .andExpect(jsonPath("$.members[1].isOldest").value(false))
    }

    @Test
    fun `PUT split-rule saves the rule and returns the members`() {
        putRule(rule(ramon.id to "60", aline.id to "40"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.splitRuleIsDefault").value(false))
            .andExpect(jsonPath("$.members[0].sharePercentage").value(60.0))
            .andExpect(jsonPath("$.members[1].sharePercentage").value(40.0))

        // An explicit 50/50 is a choice, not the default
        putRule(rule(ramon.id to "50", aline.id to "50")).andExpect(jsonPath("$.splitRuleIsDefault").value(false))
    }

    @Test
    fun `PUT split-rule answers 422 with the reason`() {
        putRule(rule(ramon.id to "60", aline.id to "30"))
            .andExpect(status().isUnprocessableEntity)
            .andExpect(jsonPath("$.reason").value("INVALID_SPLIT_RULE"))
            .andExpect(jsonPath("$.message").isNotEmpty)
        val outsider = couple.addMember(couple.createGroup(), "Outsider")
        putRule(rule(ramon.id to "60", outsider.id to "40"))
            .andExpect(status().isUnprocessableEntity)
            .andExpect(jsonPath("$.reason").value("NOT_A_GROUP_MEMBER"))
    }

    @Test
    fun `accepting an invite puts the rule back to equal parts`() {
        putRule(rule(ramon.id to "60", aline.id to "40")).andExpect(status().isOk)
        val third = couple.addMember(couple.createGroup(), "Third")
        jdbcTemplate.update(
            """INSERT INTO group_invites (group_id, inviter_user_id, invitee_email, status, token, expires_at)
               VALUES (?, ?, ?, 'PENDING', ?, NOW() + INTERVAL 7 DAY)""",
            groupId, ramon.id, third.email, "split-${System.nanoTime()}",
        )
        val inviteId = jdbcTemplate.queryForObject("SELECT id FROM group_invites WHERE invitee_email = ?", Long::class.java, third.email)

        mockMvc.perform(couple.request(post("/invites/$inviteId/accept"), third)).andExpect(status().isNoContent)

        assertEquals(mapOf(ramon.id to "33.34", aline.id to "33.33", third.id to "33.33"), percentages())
        jdbcTemplate.update("DELETE FROM group_invites WHERE id = ?", inviteId)
    }

    @Test
    fun `leaving the group turns the member's expenses into shared ones and rescales the rule`() {
        val third = couple.addMember(groupId, "Third")
        putRule(rule(ramon.id to "50", aline.id to "20", third.id to "30")).andExpect(status().isOk)
        val cardId = couple.addCard(groupId, defaultResponsible = aline.id, payer = aline.id)
        val alinePurchase = couple.addPurchase(groupId, cardId, "10.00", listOf("2031-01-10"), responsible = aline.id)
        val ramonPurchase = couple.addPurchase(groupId, cardId, "10.00", listOf("2031-01-10"), responsible = ramon.id)
        val invoiceId = couple.addInvoice(groupId, "2031-01-10", responsible = aline.id)

        mockMvc.perform(couple.request(post("/groups/leave"), aline)).andExpect(status().isNoContent)

        assertEquals(mapOf(ramon.id to "62.50", third.id to "37.50"), percentages())
        assertNull(responsibleOf("payment_notifications", alinePurchase))
        assertNull(responsibleOf("purchase_invoices", invoiceId))
        assertEquals(ramon.id, responsibleOf("payment_notifications", ramonPurchase))
        val card = jdbcTemplate.queryForMap("SELECT default_responsible_user_id d, payer_user_id p FROM payment_methods WHERE id = ?", cardId)
        assertEquals(listOf(null, null), listOf(card["d"], card["p"]))
    }

    @Test
    fun `if the move fails, the member's references are kept`() {
        val purchaseId = couple.addPurchase(groupId, null, "10.00", listOf("2031-01-10"), responsible = aline.id)

        val result = transferMemberGateway.execute(aline.id, groupId, toGroupId = 999_999_999L)

        assertTrue(result.isFailure)
        assertEquals(aline.id, responsibleOf("payment_notifications", purchaseId))
        assertEquals(2, percentages().size)
    }

    private fun responsibleOf(table: String, id: Long): Long? =
        jdbcTemplate.queryForList("SELECT responsible_user_id FROM $table WHERE id = ?", id).single()["responsible_user_id"] as Long?
}
