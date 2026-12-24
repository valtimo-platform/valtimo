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

package com.ritense.externalplugin.autodeployment

import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.databind.node.ObjectNode
import com.ritense.case_.domain.definition.CaseDefinition
import com.ritense.case_.repository.CaseDefinitionRepository
import com.ritense.externalplugin.domain.EventQueueMode
import com.ritense.externalplugin.domain.ExternalPluginConfiguration
import com.ritense.externalplugin.domain.ExternalPluginDefinition
import com.ritense.externalplugin.domain.ExternalPluginDefinitionStatus
import com.ritense.externalplugin.domain.ExternalPluginHost
import com.ritense.externalplugin.domain.ExternalPluginHostKind
import com.ritense.externalplugin.domain.ExternalPluginHostStatus
import com.ritense.externalplugin.repository.ExternalPluginConfigurationRepository
import com.ritense.externalplugin.repository.ExternalPluginDefinitionRepository
import com.ritense.externalplugin.service.ExternalPluginConfigurationService
import com.ritense.externalplugin.service.ExternalPluginHostService
import com.ritense.externalplugin.web.rest.dto.GrantedEndpointEntry
import com.ritense.externalplugin.web.rest.dto.GrantedEventEntry
import com.ritense.importer.ImportRequest
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.contract.plugin.PluginConfigurationMappingResolver
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.core.env.Environment
import java.util.Optional
import java.util.UUID

class ExternalPluginImporterTest {
    private val objectMapper = jacksonObjectMapper()

    private val hostId = UUID.fromString("11111111-1111-1111-1111-111111111111")
    private val configurationId = UUID.fromString("22222222-2222-2222-2222-222222222222")
    private val definitionId = UUID.fromString("33333333-3333-3333-3333-333333333333")

    private lateinit var environment: Environment
    private lateinit var hostService: ExternalPluginHostService
    private lateinit var configurationService: ExternalPluginConfigurationService
    private lateinit var definitionRepository: ExternalPluginDefinitionRepository
    private lateinit var configurationRepository: ExternalPluginConfigurationRepository
    private lateinit var packageDeployer: ExternalPluginPackageDeployer
    private lateinit var caseDefinitionRepository: CaseDefinitionRepository
    private lateinit var mappingResolver: PluginConfigurationMappingResolver
    private lateinit var importer: ExternalPluginImporter

    @BeforeEach
    fun setUp() {
        environment = mock()
        hostService = mock()
        configurationService = mock()
        definitionRepository = mock()
        configurationRepository = mock()
        packageDeployer = mock()
        caseDefinitionRepository = mock()
        mappingResolver = mock()

        whenever(environment.getProperty(any())).thenReturn(null)
        whenever(hostService.findById(any())).thenReturn(null)
        whenever(hostService.findByBaseUrl(any())).thenReturn(null)
        whenever(hostService.decryptedSecret(any())).thenAnswer { "test-secret" }
        whenever(configurationRepository.findById(any())).thenReturn(Optional.empty())
        whenever(definitionRepository.findByPluginIdAndVersion(any(), any())).thenReturn(definition())
        whenever(definitionRepository.save(any<ExternalPluginDefinition>())).thenAnswer { it.getArgument(0) }
        whenever(caseDefinitionRepository.findAll()).thenReturn(emptyList())
        whenever(
            hostService.register(
                any(), any(), any(), any(), anyOrNull(), anyOrNull(),
                any(), anyOrNull(), any(), any(), any(),
            )
        ).thenAnswer { invocation -> host(id = invocation.getArgument(10)) }

        importer = ExternalPluginImporter(
            environment,
            objectMapper,
            hostService,
            configurationService,
            definitionRepository,
            configurationRepository,
            packageDeployer,
            caseDefinitionRepository,
            listOf(mappingResolver),
        )
    }

    @Test
    fun `only claims external plugin descriptors under config global`() {
        assertThat(importer.supports("/global/external-plugin/dev.externalplugin.json")).isTrue()
        assertThat(importer.supports("/global/external-plugin/nested/dev.externalplugin.json")).isTrue()
        assertThat(importer.supports("/global/role/admin.role.json")).isFalse()
        assertThat(importer.supports("/case/tab/x.case-tab.json")).isFalse()
    }

    @Test
    fun `is a global import, not part of a case definition`() {
        assertThat(importer.partOfCaseDefinition()).isFalse()
        assertThat(importer.dependsOn()).isEmpty()
    }

    @Test
    fun `registers the integration and activates its configuration`() {
        importer.import(request(descriptorJson()))

        verify(hostService).register(
            eq("Local plugin host"),
            eq("http://localhost:8090"),
            eq("test-secret"),
            eq("http://localhost:8080"),
            eq("amqp://guest:guest@localhost:5672"),
            eq("valtimo-events"),
            eq(EventQueueMode.LIVE),
            anyOrNull(),
            eq(ExternalPluginHostKind.PLUGIN_HOST),
            eq(listOf("http://localhost:4200")),
            eq(hostId),
        )

        val endpoints = argumentCaptor<List<GrantedEndpointEntry>>()
        val events = argumentCaptor<List<GrantedEventEntry>>()
        verify(configurationService).create(
            eq(definitionId),
            eq("Case summary"),
            any(),
            endpoints.capture(),
            events.capture(),
            eq(listOf("gzac_api", "log")),
            eq(listOf("jsonplaceholder.typicode.com")),
            eq(configurationId),
            eq(true),
            eq(emptyList()),
        )
        assertThat(endpoints.firstValue).containsExactly(GrantedEndpointEntry("GET", "/api/v1/document/*"))
        assertThat(events.firstValue).containsExactly(GrantedEventEntry("com.ritense.valtimo.document.created"))
    }

    @Test
    fun `never contacts the host`() {
        importer.import(request(descriptorJson(withPackage = true)))

        verify(hostService, never()).uploadPlugin(any(), any(), any(), any())
        verify(packageDeployer).register(eq(hostId), any())
    }

    @Test
    fun `creates a placeholder definition when the plugin has not been discovered yet`() {
        whenever(definitionRepository.findByPluginIdAndVersion(any(), any())).thenReturn(null)

        importer.import(request(descriptorJson()))

        val saved = argumentCaptor<ExternalPluginDefinition>()
        verify(definitionRepository).save(saved.capture())
        assertThat(saved.firstValue.pluginId).isEqualTo("case-summary")
        assertThat(saved.firstValue.version).isEqualTo("0.1.0")
        assertThat(saved.firstValue.hostId).isEqualTo(hostId)
        assertThat(saved.firstValue.isPlaceholder).isTrue()

        verify(configurationService).create(
            eq(saved.firstValue.id), any(), any(), any(), any(), any(), any(), eq(configurationId), any(), any(),
        )
    }

    @Test
    fun `a second import changes nothing`() {
        whenever(hostService.findById(hostId)).thenReturn(host())
        whenever(configurationRepository.findById(configurationId))
            .thenReturn(Optional.of(ExternalPluginConfiguration(configurationId, definitionId, "Case summary")))

        importer.import(request(descriptorJson(withPackage = true)))

        verify(hostService, never()).register(
            any(), any(), any(), any(), anyOrNull(), anyOrNull(),
            any(), anyOrNull(), any(), any(), any(),
        )
        verify(hostService, never()).updateFrontendOrigins(any(), any())
        verify(hostService, never()).updateEventQueue(any(), any(), anyOrNull())
        verify(definitionRepository, never()).save(any<ExternalPluginDefinition>())
        verify(configurationService, never()).create(
            any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
        )
    }

    @Test
    fun `an existing configuration takes the descriptor's title and properties`() {
        whenever(hostService.findById(hostId)).thenReturn(host())
        val stored = ExternalPluginConfiguration(configurationId, definitionId, "Stale title")
        whenever(configurationRepository.findById(configurationId)).thenReturn(Optional.of(stored))
        whenever(configurationService.get(configurationId)).thenReturn(stored)

        importer.import(request(descriptorJson()))

        val properties = argumentCaptor<ObjectNode>()
        verify(configurationService).update(
            eq(configurationId),
            eq("Case summary"),
            properties.capture(),
            anyOrNull(),
            isNull(),
            eq(true),
        )
        assertThat(properties.firstValue.get("currency").asText()).isEqualTo("EUR")
    }

    @Test
    fun `updating an existing configuration never touches its grants`() {
        whenever(hostService.findById(hostId)).thenReturn(host())
        val stored = ExternalPluginConfiguration(configurationId, definitionId, "Case summary")
        whenever(configurationRepository.findById(configurationId)).thenReturn(Optional.of(stored))
        whenever(configurationService.get(configurationId)).thenReturn(stored)

        importer.import(request(descriptorJson()))

        // Null grantedEndpoints is what tells `update` to leave the granted sets alone.
        verify(configurationService).update(any(), any(), any(), isNull(), isNull(), any())
        verify(configurationService, never()).create(
            any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
        )
    }

    @Test
    fun `a changed base url is reported and the host row is left alone`() {
        whenever(hostService.findById(hostId)).thenReturn(host(baseUrl = "http://plugin-host:8090"))

        importer.import(request(descriptorJson()))

        verify(hostService, never()).updateFrontendOrigins(any(), any())
    }

    @Test
    fun `changed frontend origins are reconciled`() {
        whenever(hostService.findById(hostId)).thenReturn(host(frontendOrigins = "http://localhost:9999"))

        importer.import(request(descriptorJson()))

        verify(hostService).updateFrontendOrigins(hostId, listOf("http://localhost:4200"))
    }

    @Test
    fun `an integration whose base url is already registered under another id is skipped entirely`() {
        whenever(hostService.findByBaseUrl("http://localhost:8090")).thenReturn(host(id = UUID.randomUUID()))

        importer.import(request(descriptorJson(withPackage = true)))

        verify(hostService, never()).register(
            any(), any(), any(), any(), anyOrNull(), anyOrNull(),
            any(), anyOrNull(), any(), any(), any(),
        )
        verify(packageDeployer, never()).register(any(), any())
        verify(configurationService, never()).create(
            any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
        )
    }

    @Test
    fun `an app declaring packages is rejected`() {
        assertThatThrownBy {
            importer.import(request(descriptorJson(withPackage = true, kind = ExternalPluginHostKind.APP)))
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Apps serve their own plugin")
    }

    @Test
    fun `a configuration whose plugin belongs to another host is skipped`() {
        whenever(definitionRepository.findByPluginIdAndVersion(any(), any()))
            .thenReturn(definition(hostId = UUID.randomUUID()))

        importer.import(request(descriptorJson()))

        verify(definitionRepository, never()).save(any<ExternalPluginDefinition>())
        verify(configurationService, never()).create(
            any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
        )
    }

    @Test
    fun `a malformed descriptor fails the import`() {
        assertThatThrownBy { importer.import(request("{ this is not json")) }
            .isInstanceOf(Exception::class.java)
    }

    @Test
    fun `afterImport rechecks configuration issues for every case definition`() {
        val first = CaseDefinitionId.of("case-a", "1.0.0")
        val second = CaseDefinitionId.of("case-b", "1.0.0")
        val definitions = listOf(caseDefinition(first), caseDefinition(second))
        whenever(caseDefinitionRepository.findAll()).thenReturn(definitions)

        importer.afterImport(request(descriptorJson()))

        verify(mappingResolver).recheckIssuesForCaseDefinition(first)
        verify(mappingResolver).recheckIssuesForCaseDefinition(second)
    }

    @Test
    fun `a descriptor deployed from resources resolves environment placeholders before parsing`() {
        whenever(environment.getProperty("MY_HOST_SECRET")).thenReturn("resolved-secret")

        importer.import(
            request(descriptorJson(secret = "\${MY_HOST_SECRET:fallback}"), fromConfiguration = true)
        )

        verify(hostService).register(
            any(), any(), eq("resolved-secret"), any(), anyOrNull(), anyOrNull(),
            any(), anyOrNull(), any(), any(), any(),
        )
    }

    @Test
    fun `a descriptor deployed from resources falls back to the placeholder default when the property is unset`() {
        importer.import(
            request(descriptorJson(secret = "\${MY_HOST_SECRET:fallback}"), fromConfiguration = true)
        )

        verify(hostService).register(
            any(), any(), eq("fallback"), any(), anyOrNull(), anyOrNull(),
            any(), anyOrNull(), any(), any(), any(),
        )
    }

    @Test
    fun `an uploaded descriptor with an environment placeholder is rejected`() {
        whenever(environment.getProperty("spring.datasource.password")).thenReturn("db-password")

        assertThatThrownBy {
            importer.import(request(descriptorJson(title = "\${spring.datasource.password}")))
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("\${spring.datasource.password}")
            .hasMessageNotContaining("db-password")

        verify(environment, never()).getProperty(any())
        verify(hostService, never()).register(
            any(), any(), any(), any(), anyOrNull(), anyOrNull(),
            any(), anyOrNull(), any(), any(), any(),
        )
        verify(configurationService, never()).create(
            any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
        )
    }

    @Test
    fun `a package outside the classpath is rejected`() {
        assertThatThrownBy {
            importer.import(request(descriptorJson(withPackage = true, packageResource = "file:/etc/hosts")))
        }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("file:/etc/hosts")

        verify(packageDeployer, never()).register(any(), any())
    }

    @Test
    fun `a package on the classpath is registered`() {
        importer.import(request(descriptorJson(withPackage = true)))

        verify(packageDeployer).register(
            eq(hostId),
            eq(listOf(PackageDeploymentDto("classpath:case-summary-0.1.0.zip"))),
        )
    }

    private fun request(json: String, fromConfiguration: Boolean = false) = ImportRequest(
        "/global/external-plugin/dev.externalplugin.json",
        json.toByteArray(),
        fromConfiguration = fromConfiguration,
    )

    private fun descriptorJson(
        withPackage: Boolean = false,
        kind: ExternalPluginHostKind = ExternalPluginHostKind.PLUGIN_HOST,
        secret: String = "test-secret",
        title: String = "Case summary",
        packageResource: String = "classpath:case-summary-0.1.0.zip",
    ): String = """
        {
          "integrations": [
            {
              "id": "$hostId",
              "name": "Local plugin host",
              "kind": "${kind.name}",
              "baseUrl": "http://localhost:8090",
              "secret": "$secret",
              "gzacCallbackBaseUrl": "http://localhost:8080",
              "eventBrokerAmqpUrl": "amqp://guest:guest@localhost:5672",
              "eventBrokerExchange": "valtimo-events",
              "frontendOrigins": ["http://localhost:4200"],
              "packages": ${if (withPackage) """[{"resource": "$packageResource"}]""" else "[]"},
              "configurations": [
                {
                  "id": "$configurationId",
                  "title": "$title",
                  "pluginId": "case-summary",
                  "pluginVersion": "0.1.0",
                  "properties": {"currency": "EUR"},
                  "grantedCapabilities": ["gzac_api", "log"],
                  "grantedEndpoints": [{"method": "GET", "pattern": "/api/v1/document/*"}],
                  "grantedEvents": ["com.ritense.valtimo.document.created"],
                  "grantedEgress": ["jsonplaceholder.typicode.com"]
                }
              ]
            }
          ]
        }
    """.trimIndent()

    private fun caseDefinition(id: CaseDefinitionId): CaseDefinition = mock<CaseDefinition>().also {
        whenever(it.id).thenReturn(id)
    }

    private fun host(
        id: UUID = hostId,
        baseUrl: String = "http://localhost:8090",
        frontendOrigins: String? = "http://localhost:4200",
    ) = ExternalPluginHost(
        id = id,
        name = "Local plugin host",
        baseUrl = baseUrl,
        secret = "encrypted",
        status = ExternalPluginHostStatus.UNREACHABLE,
        kind = ExternalPluginHostKind.PLUGIN_HOST,
        gzacCallbackBaseUrl = "http://localhost:8080",
        eventBrokerAmqpUrl = "amqp://guest:guest@localhost:5672",
        eventBrokerExchange = "valtimo-events",
        frontendOrigins = frontendOrigins,
    )

    private fun definition(hostId: UUID = this.hostId) = ExternalPluginDefinition(
        id = definitionId,
        pluginId = "case-summary",
        version = "0.1.0",
        hostId = hostId,
        baseUrl = "http://localhost:8090/plugins/case-summary",
        status = ExternalPluginDefinitionStatus.AVAILABLE,
    )
}
