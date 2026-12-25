package br.com.nomar.controlai.config

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Duration
import java.time.Instant

// Default configuration (billing.subscription-required not set): access is open to every group,
// but authentication is still required.
@SpringBootTest
@AutoConfigureMockMvc
class OpenAccessIntegrationTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate
    @Autowired private lateinit var jwtEncoder: JwtEncoder

    private var groupId: Long? = null

    @AfterEach
    fun tearDown() {
        groupId?.let { jdbcTemplate.update("DELETE FROM `groups` WHERE id = ?", it) }
    }

    @Test
    fun `GET purchases returns 200 for a group without any subscription row`() {
        jdbcTemplate.update("INSERT INTO `groups` (name) VALUES ('Grupo Teste Acesso Liberado')")
        val id = jdbcTemplate.queryForObject("SELECT MAX(id) FROM `groups`", Long::class.java)!!
        groupId = id
        val now = Instant.now()
        val claims = JwtClaimsSet.builder()
            .subject("1")
            .issuedAt(now)
            .expiresAt(now.plus(Duration.ofHours(1)))
            .claim("groupId", id)
            .claim("email", "open-access-test@controlai.dev")
            .build()
        val token = jwtEncoder
            .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .tokenValue

        mockMvc.perform(get("/purchases").header("Authorization", "Bearer $token"))
            .andExpect(status().isOk)
    }

    @Test
    fun `GET purchases still returns 401 without a token`() {
        // Drops the default test bearer (TestAuthMockMvcConfig)
        mockMvc.perform(get("/purchases").header("Authorization", ""))
            .andExpect(status().isUnauthorized)
    }
}
