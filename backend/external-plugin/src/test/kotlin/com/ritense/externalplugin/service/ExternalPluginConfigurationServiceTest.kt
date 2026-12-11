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

package com.ritense.externalplugin.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.ritense.externalplugin.client.ExternalPluginHostClient
import com.ritense.externalplugin.domain.ExternalPluginCapability
import com.ritense.externalplugin.domain.ExternalPluginConfiguration
import com.ritense.externalplugin.domain.ExternalPluginDefinition
import com.ritense.externalplugin.domain.ExternalPluginDefinitionStatus
import com.ritense.externalplugin.domain.ExternalPluginGrantedCapability
import com.ritense.externalplugin.domain.ExternalPluginGrantedEgress
import com.ritense.externalplugin.domain.ExternalPluginGrantedEndpoint
import com.ritense.externalplugin.repository.ExternalPluginConfigurationRepository
import com.ritense.externalplugin.repository.ExternalPluginContractBindingRepository
import com.ritense.externalplugin.repository.ExternalPluginDefinitionRepository
import com.ritense.externalplugin.repository.ExternalPluginGrantedCapabilityRepository
import com.ritense.externalplugin.repository.ExternalPluginGrantedEgressRepository
import com.ritense.externalplugin.repository.ExternalPluginGrantedEndpointRepository
import com.ritense.externalplugin.repository.ExternalPluginGrantedEventRepository
import com.ritense.externalplugin.repository.ExternalPluginHostRepository
import com.ritense.externalplugin.web.rest.dto.GrantedEndpointEntry
import com.ritense.externalplugin.web.rest.dto.GrantedEventEntry
import com.ritense.plugin.service.EncryptionService
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Duration
import java.util.Optional
import java.util.UUID

/**
 * Guards the capability grant validation in [ExternalPluginConfigurationService.create]: only the
 * capabilities known to the platform ([ExternalPluginCapability]) can be granted, and every
 * capability the manifest declares must be granted. Free-form strings never reach the database.
 */
class ExternalPluginConfigurationServiceTest {

    private val objectMapper = ObjectMapper()
    private val definitionId = UUID.randomUUID()

    private lateinit var configurationRepository: ExternalPluginConfigurationRepository
    private lateinit var definitionRepository: ExternalPluginDefinitionRepository
    private lateinit var hostRepository: ExternalPluginHostRepository
    private lateinit var grantedEndpointRepository: ExternalPluginGrantedEndpointRepository
    private lateinit var grantedCapabilityRepository: ExternalPluginGrantedCapabilityRepository
    private lateinit var grantedEgressRepository: ExternalPluginGrantedEgressRepository
    private lateinit var encryptionService: EncryptionService
    private lateinit var propertyEncryptor: PluginPropertyEncryptor
    private lateinit var service: ExternalPluginConfigurationService

    @BeforeEach
    fun setUp() {
        configurationRepository = mock()
        definitionRepository = mock()
        hostRepository = mock()
        grantedEndpointRepository = mock()
        grantedCapabilityRepository = mock()
        grantedEgressRepository = mock()
        encryptionService = mock()
        propertyEncryptor = mock()
        whenever(configurationRepository.save(any<ExternalPluginConfiguration>())).thenAnswer { it.getArgument(0) }
        whenever(propertyEncryptor.encryptSecretFields(any(), anyOrNull())).thenAnswer { it.getArgument(0) }
        whenever(hostRepository.findById(any())).thenReturn(Optional.empty())
        service = ExternalPluginConfigurationService(
            configurationRepository,
            definitionRepository,
            hostRepository,
            grantedEndpointRepository,
            mock<ExternalPluginGrantedEventRepository>(),
            grantedCapabilityRepository,
            grantedEgressRepository,
            mock<ExternalPluginHostClient>(),
            propertyEncryptor,
            encryptionService,
            objectMapper,
            mock<ExternalPluginServiceTokenService>(),
            mock<ExternalPluginHostUsageResolver>(),
            "gzac.events",
            "http://localhost:8080",
            mock<ExternalPluginContractBindingRepository>(),
            mock<ExternalPluginContractJobService>(),
        )
    }

    @Test
    fun `create rejects unknown granted capability name`() {
        stubDefinition(manifestJson = null)

        assertThatThrownBy { create(grantedCapabilities = listOf("filesystem")) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Unknown capability 'filesystem'")
            .hasMessageContaining("gzac_api, http_request, kv, log, frontend_data")

        verify(configurationRepository, never()).save(any())
        verify(grantedCapabilityRepository, never()).save(any())
    }

    @Test
    fun `create rejects when a manifest-declared capability is not granted`() {
        stubDefinition(manifestJson = manifestWithCapabilities("gzac_api", "kv"))

        assertThatThrownBy { create(grantedCapabilities = listOf("gzac_api")) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("All capabilities declared in the plugin manifest must be granted")
            .hasMessageContaining("kv")

        verify(configurationRepository, never()).save(any())
    }

    @Test
    fun `create persists granted capabilities as typed values`() {
        stubDefinition(manifestJson = manifestWithCapabilities("http_request", "log"))

        val saved = create(grantedCapabilities = listOf("http_request", "log"))

        val captor = argumentCaptor<ExternalPluginGrantedCapability>()
        verify(grantedCapabilityRepository, times(2)).save(captor.capture())
        assertThat(captor.allValues).allSatisfy { assertThat(it.configurationId).isEqualTo(saved.id) }
        assertThat(captor.allValues.map { it.capability }).containsExactlyInAnyOrder(
            ExternalPluginCapability.HTTP_REQUEST,
            ExternalPluginCapability.LOG,
        )
    }

    @Test
    fun `create persists granted endpoints when they cover the manifest`() {
        stubDefinition(manifestJson = manifestWithEndpoints("GET" to "/api/v1/document/*"))

        val saved = service.create(
            definitionId = definitionId,
            title = "Covered",
            properties = objectMapper.createObjectNode(),
            grantedEndpoints = listOf(GrantedEndpointEntry("GET", "/api/v1/document/*")),
            grantedEvents = emptyList(),
        )

        val captor = argumentCaptor<ExternalPluginGrantedEndpoint>()
        verify(grantedEndpointRepository).save(captor.capture())
        assertThat(captor.firstValue.configurationId).isEqualTo(saved.id)
        assertThat(captor.firstValue.endpointPattern).isEqualTo("/api/v1/document/*")
    }

    @Test
    fun `create requires every manifest-declared endpoint to be granted`() {
        stubDefinition(
            manifestJson = manifestWithEndpoints(
                "GET" to "/api/v1/document/*",
                "POST" to "/api/v1/case/*",
            ),
        )

        assertThatThrownBy {
            service.create(
                definitionId = definitionId,
                title = "Partial",
                properties = objectMapper.createObjectNode(),
                grantedEndpoints = listOf(GrantedEndpointEntry("GET", "/api/v1/document/*")),
                grantedEvents = emptyList(),
            )
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("All endpoints declared in the plugin manifest must be granted")
            .hasMessageContaining("POST:/api/v1/case/*")

        verify(configurationRepository, never()).save(any())
        verify(grantedEndpointRepository, never()).save(any())
    }

    @Test
    fun `create rejects a granted endpoint the manifest does not declare`() {
        stubDefinition(manifestJson = manifestWithEndpoints("GET" to "/api/v1/document/*"))

        assertThatThrownBy {
            service.create(
                definitionId = definitionId,
                title = "Overreach",
                properties = objectMapper.createObjectNode(),
                grantedEndpoints = listOf(
                    GrantedEndpointEntry("GET", "/api/v1/document/*"),
                    GrantedEndpointEntry("DELETE", "/api/v1/case/*"),
                ),
                grantedEvents = emptyList(),
            )
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Granted endpoints must be declared in the plugin manifest")
            .hasMessageContaining("DELETE:/api/v1/case/*")

        verify(configurationRepository, never()).save(any())
        verify(grantedEndpointRepository, never()).save(any())
    }

    @Test
    fun `create rejects a granted event subscription the manifest does not declare`() {
        stubDefinition(manifestJson = manifestWithEvents("case.created"))

        assertThatThrownBy {
            service.create(
                definitionId = definitionId,
                title = "Extra event",
                properties = objectMapper.createObjectNode(),
                grantedEndpoints = emptyList(),
                grantedEvents = listOf(GrantedEventEntry("case.created"), GrantedEventEntry("case.deleted")),
            )
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Granted event subscriptions must be declared in the plugin manifest")
            .hasMessageContaining("case.deleted")

        verify(configurationRepository, never()).save(any())
    }

    @Test
    fun `create rejects a granted capability the manifest does not declare`() {
        stubDefinition(manifestJson = manifestWithCapabilities("gzac_api"))

        assertThatThrownBy { create(grantedCapabilities = listOf("gzac_api", "kv")) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Granted capabilities must be declared in the plugin manifest")
            .hasMessageContaining("kv")

        verify(configurationRepository, never()).save(any())
        verify(grantedCapabilityRepository, never()).save(any())
    }

    @Test
    fun `create rejects when a manifest-declared egress target is not granted`() {
        stubDefinition(manifestJson = manifestWithEgress("api.kvk.nl", "svc.vendor.com"))

        assertThatThrownBy {
            create(grantedCapabilities = listOf("http_request"), grantedEgress = listOf("api.kvk.nl"))
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("All egress targets declared in the plugin manifest must be granted")
            .hasMessageContaining("svc.vendor.com")

        verify(configurationRepository, never()).save(any())
        verify(grantedEgressRepository, never()).save(any())
    }

    @Test
    fun `create rejects a granted egress target the manifest does not declare`() {
        stubDefinition(manifestJson = manifestWithEgress("api.kvk.nl"))

        assertThatThrownBy {
            create(
                grantedCapabilities = listOf("http_request"),
                grantedEgress = listOf("api.kvk.nl", "attacker.example.com"),
            )
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Granted egress targets must be declared in the plugin manifest")
            .hasMessageContaining("attacker.example.com")

        verify(configurationRepository, never()).save(any())
        verify(grantedEgressRepository, never()).save(any())
    }

    @Test
    fun `create persists the granted egress targets verbatim`() {
        // Stored as the manifest wrote them, so what is persisted is what the admin saw and accepted.
        stubDefinition(manifestJson = manifestWithEgress("api.kvk.nl", "*.vendor.com"))

        val saved = create(
            grantedCapabilities = listOf("http_request"),
            grantedEgress = listOf("api.kvk.nl", "*.vendor.com"),
        )

        val captor = argumentCaptor<ExternalPluginGrantedEgress>()
        verify(grantedEgressRepository, times(2)).save(captor.capture())
        assertThat(captor.allValues).allSatisfy { assertThat(it.configurationId).isEqualTo(saved.id) }
        assertThat(captor.allValues.map { it.target })
            .containsExactlyInAnyOrder("api.kvk.nl", "*.vendor.com")
    }

    @Test
    fun `create rejects an x-egress-target property whose value is not an absolute URL`() {
        // Fail closed: the admin typing the URL *is* the grant, so a value GZAC cannot turn into an
        // origin has to surface as an error rather than silently granting nothing.
        stubDefinition(manifestJson = null, configSchema = egressTargetSchema())

        assertThatThrownBy {
            create(
                grantedCapabilities = emptyList(),
                properties = objectMapper.createObjectNode().put("smartDocumentsUrl", "sd.internal:8443"),
            )
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("smartDocumentsUrl")
            .hasMessageContaining("absolute http(s) URL")

        verify(configurationRepository, never()).save(any())
    }

    @Test
    fun `create accepts an absent x-egress-target value — an optional URL simply grants nothing`() {
        stubDefinition(manifestJson = null, configSchema = egressTargetSchema())

        create(grantedCapabilities = emptyList(), properties = objectMapper.createObjectNode())

        verify(configurationRepository).save(any())
    }

    @Test
    fun `create rejects an x-external-link property whose value is not an absolute URL`() {
        // Fail closed, as for egress targets: the admin entering the URL is what allows the page, so
        // a value GZAC cannot turn into a link has to surface as an error rather than allow nothing.
        stubDefinition(manifestJson = null, configSchema = externalLinkSchema())

        assertThatThrownBy {
            create(
                grantedCapabilities = emptyList(),
                properties = objectMapper.createObjectNode().put("formsUrl", "forms.example.nl/aanvragen"),
            )
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("formsUrl")
            .hasMessageContaining("absolute http(s) URL")

        verify(configurationRepository, never()).save(any())
    }

    @Test
    fun `create accepts an absent x-external-link value — an optional link simply allows no page`() {
        stubDefinition(manifestJson = null, configSchema = externalLinkSchema())

        create(grantedCapabilities = emptyList(), properties = objectMapper.createObjectNode())

        verify(configurationRepository).save(any())
    }

    @Test
    fun `the derived external links follow the stored values of the marked properties only`() {
        val config = ExternalPluginConfiguration(
            id = UUID.randomUUID(),
            definitionId = definitionId,
            title = "Config",
            properties = objectMapper.createObjectNode()
                .put("formsUrl", "https://forms.example.nl/aanvragen/")
                .put("apiKey", "ciphertext"),
        )
        stubDefinition(manifestJson = null, configSchema = externalLinkSchema())

        assertThat(service.getDerivedExternalLinks(config)).containsExactly("https://forms.example.nl/aanvragen")
    }

    @Test
    fun `update keeps the stored ciphertext when a secret property is omitted from the payload`() {
        val secretAwareService = serviceWithRealEncryptor()
        val configId = UUID.randomUUID()
        val storedProperties = objectMapper.createObjectNode()
            .put("url", "https://old.example.com")
            .put("apiKey", "stored-ciphertext")
        val config = ExternalPluginConfiguration(
            id = configId,
            definitionId = definitionId,
            title = "Config",
            properties = storedProperties,
        )
        whenever(configurationRepository.findById(configId)).thenReturn(Optional.of(config))
        stubDefinition(manifestJson = null, configSchema = secretSchema())
        whenever(encryptionService.decrypt("stored-ciphertext")).thenReturn("plain-secret")

        // The browser round-trips the masked GET response: the secret field is absent.
        val incoming = objectMapper.createObjectNode().put("url", "https://new.example.com")
        val saved = secretAwareService.update(configId, "Config", incoming)

        assertThat(saved.properties?.get("apiKey")?.asText()).isEqualTo("stored-ciphertext")
        assertThat(saved.properties?.get("url")?.asText()).isEqualTo("https://new.example.com")
        // The placeholder was never (re-)encrypted.
        verify(encryptionService, never()).encrypt(any())
    }

    @Test
    fun `update encrypts a newly supplied secret value`() {
        val secretAwareService = serviceWithRealEncryptor()
        val configId = UUID.randomUUID()
        val config = ExternalPluginConfiguration(
            id = configId,
            definitionId = definitionId,
            title = "Config",
            properties = objectMapper.createObjectNode().put("apiKey", "stored-ciphertext"),
        )
        whenever(configurationRepository.findById(configId)).thenReturn(Optional.of(config))
        stubDefinition(manifestJson = null, configSchema = secretSchema())
        whenever(encryptionService.encrypt("new-secret")).thenReturn("new-ciphertext")

        val incoming = objectMapper.createObjectNode().put("apiKey", "new-secret")
        val saved = secretAwareService.update(configId, "Config", incoming)

        assertThat(saved.properties?.get("apiKey")?.asText()).isEqualTo("new-ciphertext")
    }

    @Test
    fun `maskedProperties omits x-secret fields entirely`() {
        val secretAwareService = serviceWithRealEncryptor()
        stubDefinition(manifestJson = null, configSchema = secretSchema())
        val config = ExternalPluginConfiguration(
            id = UUID.randomUUID(),
            definitionId = definitionId,
            title = "Config",
            properties = objectMapper.createObjectNode()
                .put("url", "https://example.com")
                .put("apiKey", "stored-ciphertext"),
        )

        val masked = secretAwareService.maskedProperties(config)

        assertThat(masked.has("apiKey")).isFalse()
        assertThat(masked.get("url").asText()).isEqualTo("https://example.com")
        // Never decrypted for the read model.
        verify(encryptionService, never()).decrypt(any())
    }

    private fun serviceWithRealEncryptor(): ExternalPluginConfigurationService = ExternalPluginConfigurationService(
        configurationRepository,
        definitionRepository,
        hostRepository,
        grantedEndpointRepository,
        mock<ExternalPluginGrantedEventRepository>(),
        grantedCapabilityRepository,
        grantedEgressRepository,
        mock<ExternalPluginHostClient>(),
        PluginPropertyEncryptor(encryptionService),
        encryptionService,
        objectMapper,
        mock<ExternalPluginServiceTokenService>(),
        mock<ExternalPluginHostUsageResolver>(),
        "gzac.events",
        "http://localhost:8080",
        mock<ExternalPluginContractBindingRepository>(),
        mock<ExternalPluginContractJobService>(),
    )

    private fun secretSchema(): ObjectNode = objectMapper.readTree(
        """
        {
          "type": "object",
          "properties": {
            "url": {"type": "string"},
            "apiKey": {"type": "string", "x-secret": true}
          }
        }
        """.trimIndent(),
    ) as ObjectNode

    private fun manifestWithEndpoints(vararg endpoints: Pair<String, String>): ObjectNode =
        objectMapper.createObjectNode().apply {
            putObject("permissions").putArray("endpoints").apply {
                endpoints.forEach { (method, pattern) ->
                    addObject().put("method", method).put("pattern", pattern)
                }
            }
        }

    @Test
    fun `create refuses a definition the host has not served yet`() {
        stubPlaceholderDefinition()

        assertThatThrownBy { create(grantedCapabilities = emptyList()) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("has not been discovered on its host yet")

        verify(configurationRepository, never()).save(any())
    }

    @Test
    fun `create accepts a placeholder when the caller declared the grants up front`() {
        stubPlaceholderDefinition()

        val configuration = service.create(
            definitionId = definitionId,
            title = "Deployed from a descriptor",
            properties = objectMapper.createObjectNode(),
            grantedEndpoints = emptyList(),
            grantedEvents = emptyList(),
            allowPlaceholder = true,
        )

        assertThat(configuration.definitionId).isEqualTo(definitionId)
    }

    @Test
    fun `create persists a caller-supplied id`() {
        stubDefinition(manifestJson = null)
        val id = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")

        val configuration = service.create(
            definitionId = definitionId,
            title = "Test configuration",
            properties = objectMapper.createObjectNode(),
            grantedEndpoints = emptyList(),
            grantedEvents = emptyList(),
            id = id,
        )

        assertThat(configuration.id).isEqualTo(id)
    }

    @Test
    fun `create without an explicit id still generates one`() {
        stubDefinition(manifestJson = null)

        val first = create(grantedCapabilities = emptyList())
        val second = create(grantedCapabilities = emptyList())

        assertThat(first.id).isNotEqualTo(second.id)
    }

    private fun manifestWithBadOutputSchema(): ObjectNode = objectMapper.readTree(
        """{"provides": [{"contract": "a@1", "operations": [{"key": "op", "output": {"pattern": "["}}]}]}"""
    ) as ObjectNode

    @Test
    fun `create is refused for a definition with unusable contract schemas`() {
        stubDefinition(manifestJson = manifestWithBadOutputSchema())

        assertThatThrownBy { create(grantedCapabilities = emptyList()) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("declares contract schemas GZAC cannot use")
            .hasMessageContaining("Operation 'op' of contract 'a@1'")
        verify(configurationRepository, never()).save(any())
    }

    @Test
    fun `update is refused for a definition with unusable contract schemas`() {
        val configId = UUID.randomUUID()
        val config = ExternalPluginConfiguration(id = configId, definitionId = definitionId, title = "Config")
        whenever(configurationRepository.findById(configId)).thenReturn(Optional.of(config))
        stubDefinition(manifestJson = manifestWithBadOutputSchema())

        assertThatThrownBy { service.update(configId, "Config", objectMapper.createObjectNode()) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("declares contract schemas GZAC cannot use")
        verify(configurationRepository, never()).save(any())
    }

    @Test
    fun `a catastrophic configuration schema pattern is cut off and refused`() {
        stubDefinition(
            manifestJson = null,
            configSchema = objectMapper.readTree(
                """{"type": "object", "properties": {"x": {"type": "string", "pattern": "(.*a){8}$"}}}"""
            ) as ObjectNode,
        )
        val properties = objectMapper.createObjectNode().put("x", "a".repeat(60) + "!")

        assertThatThrownBy {
            assertTimeoutPreemptively<Unit>(Duration.ofSeconds(2)) { create(emptyList(), properties = properties) }
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("could not be checked")
    }

    @Test
    fun `a configuration schema with a remote reference is refused`() {
        stubDefinition(
            manifestJson = null,
            configSchema = objectMapper.readTree("""{"${'$'}ref": "https://schemas.example.com/config.json"}""") as ObjectNode,
        )

        assertThatThrownBy { create(emptyList()) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("invalid configuration schema")
    }

    private fun create(
        grantedCapabilities: List<String>,
        grantedEgress: List<String> = emptyList(),
        properties: ObjectNode = objectMapper.createObjectNode(),
    ): ExternalPluginConfiguration = service.create(
        definitionId = definitionId,
        title = "Test configuration",
        properties = properties,
        grantedEndpoints = emptyList(),
        grantedEvents = emptyList(),
        grantedCapabilities = grantedCapabilities,
        grantedEgress = grantedEgress,
    )

    private fun stubPlaceholderDefinition() {
        val definition = ExternalPluginDefinition(
            id = definitionId,
            pluginId = "test-plugin",
            version = "1.0.0",
            hostId = UUID.randomUUID(),
            baseUrl = "https://plugin-host.example.com",
            status = ExternalPluginDefinitionStatus.UNAVAILABLE,
            manifestJson = null,
            configSchema = null,
        )
        assertThat(definition.isPlaceholder).isTrue()
        whenever(definitionRepository.findById(definitionId)).thenReturn(Optional.of(definition))
    }

    private fun stubDefinition(manifestJson: ObjectNode?, configSchema: ObjectNode? = null) {
        val definition = ExternalPluginDefinition(
            id = definitionId,
            pluginId = "test-plugin",
            version = "1.0.0",
            hostId = UUID.randomUUID(),
            baseUrl = "https://plugin-host.example.com",
            status = ExternalPluginDefinitionStatus.AVAILABLE,
            manifestJson = manifestJson,
            configSchema = configSchema,
        )
        whenever(definitionRepository.findById(definitionId)).thenReturn(Optional.of(definition))
    }

    private fun manifestWithCapabilities(vararg capabilities: String): ObjectNode =
        objectMapper.createObjectNode().apply {
            putObject("permissions").putArray("capabilities").apply {
                capabilities.forEach { add(it) }
            }
        }

    private fun manifestWithEgress(vararg targets: String): ObjectNode =
        objectMapper.createObjectNode().apply {
            putObject("permissions").apply {
                putArray("capabilities").add("http_request")
                putArray("egress").apply { targets.forEach { add(it) } }
            }
        }

    private fun egressTargetSchema(): ObjectNode = objectMapper.readTree(
        """
        {
          "type": "object",
          "properties": {
            "smartDocumentsUrl": {"type": "string", "format": "uri", "x-egress-target": true}
          }
        }
        """.trimIndent(),
    ) as ObjectNode

    private fun externalLinkSchema(): ObjectNode = objectMapper.readTree(
        """
        {
          "type": "object",
          "properties": {
            "formsUrl": {"type": "string", "format": "uri", "x-external-link": true},
            "apiKey": {"type": "string", "x-secret": true}
          }
        }
        """.trimIndent(),
    ) as ObjectNode

    private fun manifestWithEvents(vararg eventTypes: String): ObjectNode =
        objectMapper.createObjectNode().apply {
            putArray("eventSubscriptions").apply {
                eventTypes.forEach { add(it) }
            }
        }
}
