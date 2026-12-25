package br.com.nomar.controlai.application.expense_split

import br.com.nomar.controlai.config.TestCouple
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@SpringBootTest
@AutoConfigureMockMvc
class ExpenseSplitSummaryIntegrationTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate
    @Autowired private lateinit var objectMapper: ObjectMapper
    @Autowired private lateinit var couple: TestCouple

    private var groupId = 0L
    private var categoryId = 0L
    private lateinit var ramon: TestCouple.Member
    private lateinit var aline: TestCouple.Member

    @BeforeEach
    fun setUp() {
        couple.clean()
        groupId = couple.createGroup()
        ramon = couple.addMember(groupId, "Ramon")
        aline = couple.addMember(groupId, "Aline")
        categoryId = couple.addCategory(groupId, "Mercado")
    }

    @AfterEach
    fun tearDown() = couple.clean()

    private fun createBudget(group: Long = groupId, category: Long = categoryId) {
        jdbcTemplate.update("INSERT INTO budgets (group_id, reference_month) VALUES (?, '2031-01')", group)
        jdbcTemplate.update(
            "INSERT INTO budget_items (budget_id, category_id, type, expected) SELECT id, ?, 'EXPENSE', 500 FROM budgets WHERE group_id = ?",
            category, group,
        )
    }

    private fun fetch(url: String, member: TestCouple.Member = ramon): JsonNode {
        val response = mockMvc.perform(couple.request(get(url), member)).andExpect(status().isOk).andReturn().response
        return objectMapper.readTree(response.getContentAsString(Charsets.UTF_8))
    }

    private fun summary() = fetch("/expense-split/summary?month=2031-01")

    private fun assertMoney(expected: String, node: JsonNode) =
        assertTrue(BigDecimal(expected).compareTo(node.decimalValue()) == 0, "expected $expected but was $node")

    // Ramon's card has no payer (falls to the oldest, Ramon); Aline pays hers
    private fun seedMonth() {
        createBudget()
        val ramonCard = couple.addCard(groupId, "Ramon")
        val alineCard = couple.addCard(groupId, "Aline", payer = aline.id)
        couple.addPurchase(groupId, ramonCard, "200.00", listOf("2031-01-10"), categoryId = categoryId)
        couple.addPurchase(groupId, ramonCard, "90.00", listOf("2031-01-10", "2031-02-10", "2031-03-10"), responsible = aline.id, categoryId = categoryId)
        couple.addPurchase(groupId, alineCard, "50.00", listOf("2031-01-10"), responsible = aline.id)
        couple.addPurchase(groupId, alineCard, "-20.00", listOf("2031-01-10"), merchant = "Estorno")
        couple.addPurchase(groupId, ramonCard, "999.00", listOf("2031-01-10"), cancelled = true)
        couple.addPurchase(groupId, ramonCard, "777.00", listOf("2031-02-10"))
        couple.addPurchase(groupId, null, "555.00", listOf("2031-01-10"))
    }

    @Test
    fun `settles shared, individual, installment and refunded purchases with the group's rule`() {
        seedMonth()
        mockMvc.perform(
            couple.request(put("/groups/split-rule"), ramon).contentType(MediaType.APPLICATION_JSON)
                .content("""{"shares":[{"userId":${ramon.id},"percentage":60},{"userId":${aline.id},"percentage":40}]}"""),
        ).andExpect(status().isOk)

        val json = summary()

        assertEquals("2031-01", json["month"].asText())
        assertEquals(false, json["splitRuleIsDefault"].asBoolean())
        assertMoney("260.00", json["total"])
        assertMoney("180.00", json["totalShared"])
        val (ramonRow, alineRow) = json["members"].toList()
        assertEquals("Ramon", ramonRow["name"].asText())
        assertMoney("108.00", ramonRow["sharedPart"])
        assertMoney("230.00", ramonRow["paid"])
        assertMoney("122.00", ramonRow["balance"])
        assertMoney("80.00", alineRow["individual"])
        assertMoney("72.00", alineRow["sharedPart"])
        assertMoney("152.00", alineRow["owed"])
        assertMoney("30.00", alineRow["paid"])
        assertMoney("-122.00", alineRow["balance"])
        val transfer = json["transfers"].single()
        assertEquals("Aline" to "Ramon", transfer["fromName"].asText() to transfer["toName"].asText())
        assertMoney("122.00", transfer["amount"])
    }

    @Test
    fun `the settlement total is the budget's actual total, and each category adds up`() {
        seedMonth()

        val budget = fetch("/budgets?month=2031-01")

        assertMoney(budget["totalActual"].asText(), summary()["total"])
        val item = budget["items"].single()
        assertMoney("230.00", item["actual"])
        val breakdown = item["actualByResponsible"].toList()
        assertEquals(listOf("SHARED", "MEMBER"), breakdown.map { it["responsible"]["type"].asText() })
        assertEquals("Aline", breakdown[1]["responsible"]["name"].asText())
        assertMoney("200.00", breakdown[0]["amount"])
        assertMoney("30.00", breakdown[1]["amount"])
    }

    @Test
    fun `a month without purchases is settled`() {
        createBudget()

        val json = summary()

        assertMoney("0", json["total"])
        assertEquals(0, json["transfers"].size())
        assertEquals(true, json["splitRuleIsDefault"].asBoolean())
    }

    @Test
    fun `answers 404 without a budget and 400 for an invalid month`() {
        mockMvc.perform(couple.request(get("/expense-split/summary?month=2031-01"), ramon)).andExpect(status().isNotFound)
        mockMvc.perform(couple.request(get("/expense-split/summary?month=2031-13"), ramon)).andExpect(status().isBadRequest)
        mockMvc.perform(couple.request(get("/expense-split/summary"), ramon)).andExpect(status().isBadRequest)
    }

    @Test
    fun `another group only sees its own month`() {
        seedMonth()
        val otherGroup = couple.createGroup()
        val outsider = couple.addMember(otherGroup, "Outsider")
        createBudget(otherGroup, couple.addCategory(otherGroup, "Mercado"))

        val json = fetch("/expense-split/summary?month=2031-01", outsider)

        assertMoney("0", json["total"])
        assertEquals(listOf("Outsider"), json["members"].map { it["name"].asText() })
    }
}
