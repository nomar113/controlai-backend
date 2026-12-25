package br.com.nomar.controlai.config

import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.stereotype.Component
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import java.time.Duration
import java.time.Instant

// Fixture of the expense split tests: a group of its own with several members, a card, a category
// and purchases. Everything it creates belongs to its groups and users, and clean() removes it.
@Component
class TestCouple(private val jdbcTemplate: JdbcTemplate, private val jwtEncoder: JwtEncoder) {

    data class Member(val id: Long, val groupId: Long, val email: String)

    fun createGroup(): Long {
        jdbcTemplate.update("INSERT INTO `groups` (name) VALUES (?)", GROUP_NAME)
        return maxId("`groups`")
    }

    // Each call joins later than the previous one, so the first member is the oldest
    fun addMember(groupId: Long, name: String): Member {
        val email = "${name.lowercase()}-${System.nanoTime()}$EMAIL_SUFFIX"
        jdbcTemplate.update("INSERT INTO users (name, email) VALUES (?, ?)", name, email)
        val userId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", Long::class.java, email)!!
        jdbcTemplate.update("INSERT INTO group_members (group_id, user_id) VALUES (?, ?)", groupId, userId)
        return Member(userId, groupId, email)
    }

    fun addCard(groupId: Long, name: String = "Cartão", defaultResponsible: Long? = null, payer: Long? = null, digits: String? = null): Long {
        val cardId = insertCard(groupId, name, defaultResponsible, payer)
        if (digits != null) {
            jdbcTemplate.update(
                "INSERT INTO sub_cards (payment_method_id, last_four_digits, type) VALUES (?, ?, 'PHYSICAL_HOLDER')", cardId, digits,
            )
        }
        return cardId
    }

    private fun insertCard(groupId: Long, name: String, defaultResponsible: Long?, payer: Long?): Long {
        jdbcTemplate.update("INSERT INTO holders (group_id, name) VALUES (?, ?)", groupId, "Titular ${System.nanoTime()}")
        jdbcTemplate.update(
            """INSERT INTO payment_methods (group_id, name, type, holder_id, default_responsible_user_id, payer_user_id)
               VALUES (?, ?, 'CREDIT_CARD', ?, ?, ?)""",
            groupId, name, maxId("holders"), defaultResponsible, payer,
        )
        return maxId("payment_methods")
    }

    fun addCategory(groupId: Long, name: String): Long {
        jdbcTemplate.update("INSERT INTO categories (group_id, name) VALUES (?, ?)", groupId, name)
        return maxId("categories")
    }

    // One purchase with one installment per due date, each worth amount / dueDates.size
    fun addPurchase(
        groupId: Long,
        cardId: Long?,
        amount: String,
        dueDates: List<String>,
        responsible: Long? = null,
        categoryId: Long? = null,
        merchant: String = "Loja",
        cancelled: Boolean = false,
    ): Long {
        jdbcTemplate.update(
            """INSERT INTO payment_notifications (group_id, purchased_at, amount, merchant_name, number_of_installments, origin,
                   origin_type, category_id, payment_method_id, responsible_user_id, cancelled_at)
               VALUES (?, ?, ?, ?, ?, 'MANUAL', 'MANUAL', ?, ?, ?, IF(?, NOW(), NULL))""",
            groupId, "${dueDates.first()} 12:00:00", amount, merchant, dueDates.size, categoryId, cardId, responsible, cancelled,
        )
        val id = maxId("payment_notifications")
        dueDates.forEachIndexed { index, dueDate ->
            jdbcTemplate.update(
                "INSERT INTO installments (group_id, parent_id, installment_number, total_installments, amount, due_date) VALUES (?, ?, ?, ?, ? / ?, ?)",
                groupId, id, index + 1, dueDates.size, amount.toBigDecimal(), dueDates.size, dueDate,
            )
        }
        return id
    }

    fun addInvoice(groupId: Long, date: String, responsible: Long? = null, merchant: String = "Mercado"): Long {
        jdbcTemplate.update(
            "INSERT INTO purchase_invoices (group_id, merchant_name, access_key, total, date, responsible_user_id) VALUES (?, ?, ?, 10.00, ?, ?)",
            groupId, merchant, System.nanoTime().toString().padStart(44, '0'), "$date 12:00:00", responsible,
        )
        return maxId("purchase_invoices")
    }

    fun request(builder: MockHttpServletRequestBuilder, member: Member): MockHttpServletRequestBuilder =
        builder.header(HttpHeaders.AUTHORIZATION, "Bearer ${tokenOf(member)}")

    private fun tokenOf(member: Member): String {
        val now = Instant.now()
        val claims = JwtClaimsSet.builder().subject(member.id.toString()).issuedAt(now).expiresAt(now.plus(Duration.ofHours(1)))
            .claim("groupId", member.groupId).claim("email", member.email).build()
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).tokenValue
    }

    fun clean() {
        val userIds = jdbcTemplate.queryForList("SELECT id FROM users WHERE email LIKE ?", Long::class.java, "%$EMAIL_SUFFIX")
        val groupIds = (
            jdbcTemplate.queryForList("SELECT id FROM `groups` WHERE name = ?", Long::class.java, GROUP_NAME) +
                userIds.flatMap { jdbcTemplate.queryForList("SELECT group_id FROM group_members WHERE user_id = ?", Long::class.java, it) }
            ).distinct()
        val purge = br.com.nomar.controlai.application.account_deletion.application.AccountPurgeProvider
        groupIds.forEach { id ->
            (purge.GROUP_FINANCIAL_DATA_IN_FK_ORDER + purge.GROUP_ACCESS_DATA)
                .forEach { jdbcTemplate.update("DELETE FROM ${it.name} WHERE ${it.condition}", id) }
        }
        userIds.forEach { id -> purge.PERSONAL_DATA_IN_FK_ORDER.forEach { jdbcTemplate.update("DELETE FROM ${it.name} WHERE ${it.condition}", id) } }
        groupIds.forEach { jdbcTemplate.update("DELETE FROM `groups` WHERE id = ?", it) }
    }

    private fun maxId(table: String): Long = jdbcTemplate.queryForObject("SELECT MAX(id) FROM $table", Long::class.java)!!

    companion object {
        private const val GROUP_NAME = "Test Couple"
        private const val EMAIL_SUFFIX = "@couple.test"
    }
}
