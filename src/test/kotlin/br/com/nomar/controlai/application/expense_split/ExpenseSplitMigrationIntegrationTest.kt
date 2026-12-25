package br.com.nomar.controlai.application.expense_split

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.UncategorizedSQLException
import org.springframework.jdbc.core.JdbcTemplate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@SpringBootTest
class ExpenseSplitMigrationIntegrationTest {

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Test
    fun `responsible and payer columns are nullable, so existing rows need no backfill`() {
        val nullable = jdbcTemplate.queryForList(
            """SELECT CONCAT(table_name, '.', column_name) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND is_nullable = 'YES'
                 AND column_name IN ('responsible_user_id', 'default_responsible_user_id', 'payer_user_id')""",
            String::class.java,
        ).map { it.lowercase() }.toSet()

        assertEquals(
            setOf(
                "payment_notifications.responsible_user_id",
                "purchase_invoices.responsible_user_id",
                "payment_methods.default_responsible_user_id",
                "payment_methods.payer_user_id",
            ),
            nullable,
        )
    }

    @Test
    fun `a share outside 0-100 is rejected by the database`() {
        val failure = runCatching {
            jdbcTemplate.update("INSERT INTO group_split_shares (group_id, user_id, percentage) VALUES (1, 1, 100.01)")
        }.exceptionOrNull()

        assertTrue(failure is DataIntegrityViolationException || failure is UncategorizedSQLException, "was $failure")
    }
}
