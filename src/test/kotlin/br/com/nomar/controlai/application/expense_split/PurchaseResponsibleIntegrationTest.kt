package br.com.nomar.controlai.application.expense_split

import br.com.nomar.controlai.application.payments_notification.application.SavePaymentNotificationProvider
import br.com.nomar.controlai.application.payments_notification.entrypoint.database.model.PaymentNotification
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.math.BigDecimal
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull

@SpringBootTest
@AutoConfigureMockMvc
class PurchaseResponsibleIntegrationTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate
    @Autowired private lateinit var couple: TestCouple
    @Autowired private lateinit var saveProvider: SavePaymentNotificationProvider

    private var groupId = 0L
    private lateinit var ramon: TestCouple.Member
    private lateinit var aline: TestCouple.Member
    private lateinit var outsider: TestCouple.Member

    @BeforeEach
    fun setUp() {
        couple.clean()
        groupId = couple.createGroup()
        ramon = couple.addMember(groupId, "Ramon")
        aline = couple.addMember(groupId, "Aline")
        outsider = couple.addMember(couple.createGroup(), "Outsider")
    }

    @AfterEach
    fun tearDown() = couple.clean()

    private fun send(builder: MockHttpServletRequestBuilder, body: String, member: TestCouple.Member = ramon) =
        mockMvc.perform(couple.request(builder, member).contentType(MediaType.APPLICATION_JSON).content(body))

    private fun fetch(url: String) = mockMvc.perform(couple.request(get(url), ramon))

    private fun memberBody(id: Long) = """{"responsible":{"type":"MEMBER","userId":$id}}"""
    private val sharedBody = """{"responsible":{"type":"SHARED"}}"""

    private fun responsibleOf(table: String, id: Long): Long? =
        jdbcTemplate.queryForList("SELECT responsible_user_id FROM $table WHERE id = ?", id).single()["responsible_user_id"] as Long?

    // ---- Default on creation (RF2.2) ----

    private fun smsPurchase(digits: String?) = saveProvider.execute(
        PaymentNotification(
            groupId = groupId, cardLastDigits = digits, purchasedAt = Instant.parse("2031-01-10T12:00:00Z"),
            amount = BigDecimal("42.00"), merchantName = "Padaria", origin = "NUBANK", originType = "SMS",
        ),
    ).getOrThrow()

    @Test
    fun `an automatic purchase takes the default of the card it was matched to`() {
        couple.addCard(groupId, defaultResponsible = aline.id, digits = "4321")

        assertEquals(aline.id, responsibleOf("payment_notifications", smsPurchase("4321").id))
    }

    @Test
    fun `an automatic purchase without a card is shared`() {
        assertNull(responsibleOf("payment_notifications", smsPurchase("9999").id))
    }

    private fun manualBody(cardId: Long, responsible: String = "") =
        """{"merchantName":"Loja","amount":10,"purchasedAt":"2031-01-10T12:00:00Z","paymentMethodId":$cardId$responsible}"""

    @Test
    fun `a manual purchase uses the card default unless the responsible is informed`() {
        val cardId = couple.addCard(groupId, defaultResponsible = aline.id)

        send(post("/payments/notifications/manual"), manualBody(cardId))
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.responsible.type").value("MEMBER"))
            .andExpect(jsonPath("$.responsible.userId").value(aline.id))
            .andExpect(jsonPath("$.responsible.name").value("Aline"))
        send(post("/payments/notifications/manual"), manualBody(cardId, ""","responsible":{"type":"SHARED"}""").replace("Loja", "Mercado"))
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.responsible.type").value("SHARED"))
            .andExpect(jsonPath("$.responsible.userId").doesNotExist())
    }

    @Test
    fun `a manual purchase for someone outside the group is rejected and nothing is saved`() {
        val cardId = couple.addCard(groupId)

        send(post("/payments/notifications/manual"), manualBody(cardId, ""","responsible":{"type":"MEMBER","userId":${outsider.id}}"""))
            .andExpect(status().isUnprocessableEntity)
            .andExpect(jsonPath("$.reason").value("NOT_A_GROUP_MEMBER"))

        assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment_notifications WHERE group_id = ?", Int::class.java, groupId))
    }

    @Test
    fun `a pending NFC-e accepts a responsible`() {
        val qr = "http://www4.fazenda.rj.gov.br/consultaNFCe/QRCode" +
            "?p=33260253358724000682650010000901721678115882|2|1|1|c77e3a5c4f7a9ad7d25fee080cac222faac1219d"

        send(post("/purchases/invoices/pending"), """{"qrCodeContent":"$qr","responsible":{"type":"MEMBER","userId":${aline.id}}}""")
            .andExpect(status().isCreated)

        val id = jdbcTemplate.queryForObject("SELECT id FROM purchase_invoices WHERE group_id = ?", Long::class.java, groupId)!!
        assertEquals(aline.id, responsibleOf("purchase_invoices", id))
    }

    // ---- PATCH responsible ----

    @Test
    fun `changing the responsible of either side of an associated pair changes both`() {
        val invoiceId = couple.addInvoice(groupId, "2031-01-10")
        val purchaseId = couple.addPurchase(groupId, couple.addCard(groupId), "10.00", listOf("2031-01-10"))
        jdbcTemplate.update("UPDATE payment_notifications SET purchase_invoice_id = ? WHERE id = ?", invoiceId, purchaseId)

        send(patch("/payments/notifications/$purchaseId/responsible"), memberBody(aline.id))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.responsible.name").value("Aline"))
            .andExpect(jsonPath("$.associatedInvoice.id").value(invoiceId))
        assertEquals(aline.id, responsibleOf("purchase_invoices", invoiceId))

        send(patch("/purchases/invoices/$invoiceId/responsible"), sharedBody)
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.responsible.type").value("SHARED"))
        assertNull(responsibleOf("payment_notifications", purchaseId))
        assertNull(responsibleOf("purchase_invoices", invoiceId))
    }

    @Test
    fun `choosing the same responsible again is fine`() {
        val id = couple.addInvoice(groupId, "2031-01-10", responsible = aline.id)
        send(patch("/purchases/invoices/$id/responsible"), memberBody(aline.id)).andExpect(status().isOk)
    }

    @Test
    fun `PATCH rejects outsiders, unknown purchases and bodies without a clear responsible`() {
        val id = couple.addPurchase(groupId, null, "10.00", listOf("2031-01-10"), responsible = aline.id)
        val url = "/payments/notifications/$id/responsible"

        send(patch(url), memberBody(outsider.id)).andExpect(status().isUnprocessableEntity).andExpect(jsonPath("$.reason").value("NOT_A_GROUP_MEMBER"))
        send(patch(url), "{}").andExpect(status().isBadRequest)
        send(patch(url), """{"responsible":{"type":"MEMBER"}}""").andExpect(status().isBadRequest)
        send(patch(url), """{"responsible":{"type":"SHARED","userId":${aline.id}}}""").andExpect(status().isBadRequest)
        send(patch(url), sharedBody, member = outsider).andExpect(status().isNotFound)

        assertEquals(aline.id, responsibleOf("payment_notifications", id))
    }

    // ---- Association (RF1.4) and card change (RF2.3) ----

    @Test
    fun `associating keeps the notification's responsible, from both sides`() {
        val first = couple.addInvoice(groupId, "2031-01-10", responsible = ramon.id)
        val second = couple.addInvoice(groupId, "2031-01-10")
        val alinePurchase = couple.addPurchase(groupId, null, "10.00", listOf("2031-01-10"), responsible = aline.id)
        val sharedPurchase = couple.addPurchase(groupId, null, "10.00", listOf("2031-01-10"))

        send(patch("/purchases/invoices/$first/associate"), """{"paymentNotificationId":$sharedPurchase}""").andExpect(status().isOk)
        send(patch("/payments/notifications/$alinePurchase/associate"), """{"purchaseInvoiceId":$second}""").andExpect(status().isOk)

        assertNull(responsibleOf("purchase_invoices", first))
        assertEquals(aline.id, responsibleOf("purchase_invoices", second))
    }

    @Test
    fun `changing the card does not change the responsible`() {
        val purchaseId = couple.addPurchase(groupId, couple.addCard(groupId), "10.00", listOf("2031-01-10"), responsible = ramon.id)
        val alineCard = couple.addCard(groupId, defaultResponsible = aline.id)

        send(patch("/payments/notifications/$purchaseId/payment-method"), """{"paymentMethodId":$alineCard}""").andExpect(status().isOk)

        assertEquals(ramon.id, responsibleOf("payment_notifications", purchaseId))
    }

    // ---- Filters ----

    private fun assertFiltered(url: String) {
        fun expect(filter: String, vararg merchants: String) {
            fetch("$url&$filter").andExpect(status().isOk)
                .andExpect(jsonPath("$.content[*].merchantName").value(org.hamcrest.Matchers.containsInAnyOrder(*merchants)))
                .andExpect(jsonPath("$.totalElements").value(merchants.size))
        }
        expect("", "Casa", "Tenis", "Vestido")
        expect("responsible=SHARED", "Casa")
        expect("responsible=${aline.id}", "Vestido")
        fetch("$url&responsible=${aline.id}").andExpect(jsonPath("$.content[0].responsible.name").value("Aline"))
        fetch("$url&responsible=abc").andExpect(status().isBadRequest)
    }

    @Test
    fun `both lists filter by responsible`() {
        val cardId = couple.addCard(groupId)
        listOf("Casa" to null, "Tenis" to ramon.id, "Vestido" to aline.id).forEach { (merchant, owner) ->
            couple.addPurchase(groupId, cardId, "10.00", listOf("2031-01-10"), responsible = owner, merchant = merchant)
            couple.addInvoice(groupId, "2031-01-10", responsible = owner, merchant = merchant)
        }

        assertFiltered("/payments/notifications?month=2031-01")
        assertFiltered("/purchases/invoices?month=2031-01")
        fetch("/purchases").andExpect(jsonPath("$[?(@.responsible.name == 'Aline')]").value(org.hamcrest.Matchers.hasSize<Any>(2)))
    }
}
