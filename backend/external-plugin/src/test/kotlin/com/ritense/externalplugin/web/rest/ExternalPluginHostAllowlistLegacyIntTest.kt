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
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.TestPropertySource

/**
 * Nothing configured keeps the pre-13.57 behaviour: any origin is accepted (with a startup
 * warning). Empty value clears the module test config's explicit opt-out.
 */
@TestPropertySource(properties = ["valtimo.external-plugin.allow-any-host-origin="])
class ExternalPluginHostAllowlistLegacyIntTest @Autowired constructor(
    private val properties: ExternalPluginHostSecurityProperties,
    private val hostService: ExternalPluginHostService,
    private val hostRepository: ExternalPluginHostRepository,
) : BaseIntegrationTest() {

    @AfterEach
    fun tearDown() = hostRepository.deleteAll()

    @Test
    fun `accepts any origin when no allowlist and no opt-out are configured`() {
        assertThat(properties.allowAnyHostOrigin).isNull()
        assertThat(properties.effectiveAllowedHostOrigins).isEmpty()

        val host = hostService.register(
            name = "anywhere",
            baseUrl = "https://anywhere.example.org",
            secret = "test-secret-at-least-16",
            gzacCallbackBaseUrl = "http://localhost:8080",
            eventBrokerAmqpUrl = null,
            eventBrokerExchange = null,
        )

        assertThat(host.baseUrl).isEqualTo("https://anywhere.example.org")
    }
}
