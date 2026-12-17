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

package com.ritense.processdocument.resolver

import com.ritense.case_.caseconfiguration.domain.CaseConfigurationDeclaration
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationDeclarationId
import com.ritense.case_.caseconfiguration.service.CaseConfigurationService
import com.ritense.document.domain.Document
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinitionId
import com.ritense.document.service.DocumentService
import com.ritense.processdocument.domain.impl.OperatonProcessInstanceId
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.contract.document.CaseDocumentResolutionException
import com.ritense.valtimo.contract.document.CaseDocumentResolver
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.operaton.bpm.engine.delegate.DelegateTask
import java.util.UUID

class CaseConfigurationValueResolverFactoryTest {

    private val caseDefinitionId = CaseDefinitionId.of("mail-case", "1.0.0")

    private lateinit var processDocumentService: ProcessDocumentService
    private lateinit var documentService: DocumentService
    private lateinit var caseDocumentResolver: CaseDocumentResolver
    private lateinit var caseConfigurationService: CaseConfigurationService
    private lateinit var resolver: CaseConfigurationValueResolverFactory
    private lateinit var document: Document

    @BeforeEach
    fun setUp() {
        processDocumentService = mock()
        documentService = mock()
        caseDocumentResolver = mock()
        caseConfigurationService = mock()
        resolver = CaseConfigurationValueResolverFactory(
            processDocumentService,
            documentService,
            caseDocumentResolver,
            caseConfigurationService
        )
        document = mock()
        whenever(document.definitionId()).thenReturn(JsonSchemaDocumentDefinitionId.existingId("mail-case", caseDefinitionId))
    }

    @Test
    fun `should have config prefix`() {
        assertThat(resolver.supportedPrefix()).isEqualTo("config")
    }

    @Test
    fun `should resolve a key for the case document of a process instance`() {
        val processInstanceId = UUID.randomUUID().toString()
        val variableScope: DelegateTask = mock()
        whenever(processDocumentService.getCaseDocument(OperatonProcessInstanceId(processInstanceId), variableScope)).thenReturn(document)
        whenever(caseConfigurationService.resolveValue(caseDefinitionId, "notificationEmail")).thenReturn("afdeling@example.com")

        val result = resolver.createResolver(processInstanceId, variableScope).apply("notificationEmail")

        assertThat(result).isEqualTo("afdeling@example.com")
    }

    @Test
    fun `should resolve a key for the case document of a document id`() {
        val documentId = UUID.randomUUID()
        val caseDocumentId = UUID.randomUUID()
        whenever(caseDocumentResolver.resolveCaseDocumentId(documentId)).thenReturn(caseDocumentId)
        whenever(documentService.get(caseDocumentId.toString())).thenReturn(document)
        whenever(caseConfigurationService.resolveValue(caseDefinitionId, "mailProvider")).thenReturn("smtp")

        assertThat(resolver.createResolver(documentId.toString()).apply("mailProvider")).isEqualTo("smtp")
    }

    @Test
    fun `should resolve a JSON pointer into a JSON value`() {
        val processInstanceId = UUID.randomUUID().toString()
        val variableScope: DelegateTask = mock()
        whenever(processDocumentService.getCaseDocument(OperatonProcessInstanceId(processInstanceId), variableScope)).thenReturn(document)
        whenever(caseConfigurationService.resolveValue(caseDefinitionId, "myConfig"))
            .thenReturn(mapOf("path" to mapOf("to" to "value", "list" to listOf(1, 2))))

        val resolve = resolver.createResolver(processInstanceId, variableScope)

        assertThat(resolve.apply("/myConfig")).isEqualTo(mapOf("path" to mapOf("to" to "value", "list" to listOf(1, 2))))
        assertThat(resolve.apply("/myConfig/path")).isEqualTo(mapOf("to" to "value", "list" to listOf(1, 2)))
        assertThat(resolve.apply("/myConfig/path/to")).isEqualTo("value")
        assertThat(resolve.apply("/myConfig/path/list/1")).isEqualTo(2)
        assertThat(resolve.apply("/myConfig/path/unknown")).isNull()
    }

    @Test
    fun `should resolve a JSON pointer to a non-JSON value`() {
        val processInstanceId = UUID.randomUUID().toString()
        val variableScope: DelegateTask = mock()
        whenever(processDocumentService.getCaseDocument(OperatonProcessInstanceId(processInstanceId), variableScope)).thenReturn(document)
        whenever(caseConfigurationService.resolveValue(caseDefinitionId, "mail.provider")).thenReturn("smtp")

        val resolve = resolver.createResolver(processInstanceId, variableScope)

        assertThat(resolve.apply("/mail.provider")).isEqualTo("smtp")
        assertThat(resolve.apply("/mail.provider/path")).isNull()
    }

    @Test
    fun `should fail when no case document is found for a document id`() {
        val documentId = UUID.randomUUID()
        whenever(caseDocumentResolver.resolveCaseDocumentId(documentId))
            .thenThrow(CaseDocumentResolutionException("No building block instance found for document id $documentId"))

        assertThrows<CaseDocumentResolutionException> {
            resolver.createResolver(documentId.toString())
        }
    }

    @Test
    fun `should offer the declared keys`() {
        whenever(caseConfigurationService.getDeclarations(caseDefinitionId)).thenReturn(
            listOf(CaseConfigurationDeclaration(CaseConfigurationDeclarationId(caseDefinitionId, "notificationEmail"), null))
        )
        whenever(caseConfigurationService.getDeclaredKeys("mail-case")).thenReturn(listOf("mailProvider", "notificationEmail"))

        assertThat(resolver.getResolvableKeyOptions(caseDefinitionId).map { it.path }).containsExactly("config:notificationEmail")
        assertThat(resolver.getResolvableKeyOptions("mail-case").map { it.path })
            .containsExactly("config:mailProvider", "config:notificationEmail")
    }

    @Test
    fun `should refuse writing values`() {
        assertThrows<UnsupportedOperationException> {
            resolver.handleValues(UUID.randomUUID(), mapOf("notificationEmail" to "x"))
        }
    }
}
