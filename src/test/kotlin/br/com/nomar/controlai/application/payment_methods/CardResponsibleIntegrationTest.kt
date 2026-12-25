package br.com.nomar.controlai.application.payment_methods

import br.com.nomar.controlai.config.TestCouple
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest
@AutoConfigureMockMvc
class CardResponsibleIntegrationTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate
    @Autowired private lateinit var couple: TestCouple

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

    private fun send(builder: MockHttpServletRequestBuilder, body: String) =
        mockMvc.perform(couple.request(builder, ramon).contentType(MediaType.APPLICATION_JSON).content(body))

    private fun holderId(cardId: Long) =
        jdbcTemplate.queryForObject("SELECT holder_id FROM payment_methods WHERE id = ?", Long::class.java, cardId)

    private fun body(holderId: Long?, extra: String = "") =
        """{"name":"Nubank","type":"CREDIT_CARD","holderId":$holderId$extra}"""

    @Test
    fun `a card without the new fields is shared and paid by the oldest member`() {
        val existing = couple.addCard(groupId)

        send(post("/payment-methods"), body(holderId(existing)))
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.defaultResponsible.type").value("SHARED"))
            .andExpect(jsonPath("$.payerUserId").isEmpty)
            .andExpect(jsonPath("$.resolvedPayerUserId").value(ramon.id))
    }

    @Test
    fun `a card can be created with a default responsible and a payer`() {
        val existing = couple.addCard(groupId)
        val extra = ""","defaultResponsible":{"type":"MEMBER","userId":${aline.id}},"payerUserId":${aline.id}"""

        send(post("/payment-methods"), body(holderId(existing), extra))
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.defaultResponsible.userId").value(aline.id))
            .andExpect(jsonPath("$.defaultResponsible.name").value("Aline"))
            .andExpect(jsonPath("$.payerUserId").value(aline.id))
            .andExpect(jsonPath("$.resolvedPayerUserId").value(aline.id))
    }

    @Test
    fun `an update without the new fields keeps them, and SHARED clears the default`() {
        val id = couple.addCard(groupId, defaultResponsible = aline.id, payer = aline.id)

        send(put("/payment-methods/$id"), body(holderId(id)))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.defaultResponsible.userId").value(aline.id))
            .andExpect(jsonPath("$.payerUserId").value(aline.id))

        send(put("/payment-methods/$id"), body(holderId(id), ""","defaultResponsible":{"type":"SHARED"},"payerUserId":${ramon.id}"""))
            .andExpect(status().isOk)
        mockMvc.perform(couple.request(get("/payment-methods/$id"), aline))
            .andExpect(jsonPath("$.defaultResponsible.type").value("SHARED"))
            .andExpect(jsonPath("$.payerUserId").value(ramon.id))
        mockMvc.perform(couple.request(get("/payment-methods"), aline))
            .andExpect(jsonPath("$[0].resolvedPayerUserId").value(ramon.id))
    }

    @Test
    fun `someone from outside the group is rejected as default or payer`() {
        val id = couple.addCard(groupId)
        val outsider = couple.addMember(couple.createGroup(), "Outsider")

        listOf(""","payerUserId":${outsider.id}""", ""","defaultResponsible":{"type":"MEMBER","userId":${outsider.id}}""").forEach { extra ->
            send(put("/payment-methods/$id"), body(holderId(id), extra))
                .andExpect(status().isUnprocessableEntity)
                .andExpect(jsonPath("$.reason").value("NOT_A_GROUP_MEMBER"))
            send(post("/payment-methods"), body(holderId(id), extra)).andExpect(status().isUnprocessableEntity)
        }
    }
}
