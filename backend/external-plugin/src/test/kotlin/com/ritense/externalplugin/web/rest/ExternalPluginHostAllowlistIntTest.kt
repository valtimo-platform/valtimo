/*
 * Copyright 2015-2026 Ritense BV, the Netherlands.
 *
 * Licensed under EUPL, Version 1.2 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ritense.externalplugin.web.rest

import com.ritense.externalplugin.BaseIntegrationTest
import com.ritense.externalplugin.autoconfigure.ExternalPluginHostSecurityProperties
import com.ritense.externalplugin.repository.ExternalPluginHostRepository
import com.ritense.externalplugin.service.ExternalPluginHostService
import com.ritense.valtimo.contract.authentication.AuthoritiesConstants.ADMIN
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

private const val PLATFORM_HOST = "https://platform-host.example.com"
private const val CUSTOMER_HOST = "https://customer-host.example.org"

/**
 * The allowlist through the real Spring binding: a platform default plus a customer addition, the
 * addition written as a list — the form `@Value` used to drop silently.
 */
@AutoConfigureMockMvc
@TestPropertySource(
    properties = [
        "valtimo.external-plugin.allow-any-host-origin=false",
        "valtimo.external-plugin.allowed-host-origins=$PLATFORM_HOST",
        "valtimo.external-plugin.additional-allowed-host-origins[0]=$CUSTOMER_HOST",
    ]
)
class ExternalPluginHostAllowlistIntTest @Autowired constructor(
    private val mockMvc: MockMvc,
    private val properties: ExternalPluginHostSecurityProperties,
    private val hostService: ExternalPluginHostService,
    private val hostRepository: ExternalPluginHostRepository,
) : BaseIntegrationTest() {

    @AfterEach
    fun tearDown() = hostRepository.deleteAll()

    @Test
    fun `merges the platform default and the customer addition`() {
        assertThat(properties.effectiveAllowedHostOrigins).containsExactly(PLATFORM_HOST, CUSTOMER_HOST)

        listOf(PLATFORM_HOST, CUSTOMER_HOST).forEach { baseUrl ->
            val host = hostService.register(
                name = baseUrl,
                baseUrl = baseUrl,
                secret = "test-secret-at-least-16",
                gzacCallbackBaseUrl = "http://localhost:8080",
                eventBrokerAmqpUrl = null,
                eventBrokerExchange = null,
            )
            assertThat(host.baseUrl).isEqualTo(baseUrl)
        }
    }

    @Test
    @WithMockUser(authorities = [ADMIN])
    fun `refuses an origin outside the allowlist with a message the add-host modal can show`() {
        mockMvc.perform(
            post("/api/management/v1/external-plugin/host")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                        "name": "elsewhere",
                        "baseUrl": "https://collector.attacker.tld",
                        "secret": "test-secret-at-least-16",
                        "gzacCallbackBaseUrl": "http://localhost:8080",
                        "eventBrokerAmqpUrl": null,
                        "eventBrokerExchange": null
                    }
                    """.trimIndent()
                )
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.detail").value(containsString("not an allowed plugin host address")))
            .andExpect(jsonPath("$.detail").value(containsString("additional-allowed-host-origins")))

        assertThat(hostRepository.findAll()).isEmpty()
    }
}
