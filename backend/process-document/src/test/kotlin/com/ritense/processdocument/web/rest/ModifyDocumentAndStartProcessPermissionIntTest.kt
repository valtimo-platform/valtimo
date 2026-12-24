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

package com.ritense.processdocument.web.rest

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.document.domain.event.DocumentModifiedEvent
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.document.service.DocumentService
import com.ritense.processdocument.BaseIntegrationTest
import com.ritense.valtimo.contract.authentication.AuthoritiesConstants.USER
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RuntimeService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.util.UUID

@RecordApplicationEvents
class ModifyDocumentAndStartProcessPermissionIntTest : BaseIntegrationTest() {

    @Autowired
    private lateinit var webApplicationContext: WebApplicationContext

    @Autowired
    private lateinit var documentService: DocumentService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    private lateinit var runtimeService: RuntimeService

    @Autowired
    private lateinit var applicationEvents: ApplicationEvents

    private lateinit var mockMvc: MockMvc
    private lateinit var caseId: UUID

    @BeforeEach
    fun init() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build()
        caseId = createCase(street = "main")
        applicationEvents.clear()
    }

    @Test
    @WithMockUser(username = "user@ritense.com", authorities = [USER, PROCESS_STARTER])
    fun `should not touch the case when the user may not modify it`() {
        modifyDocumentAndStartProcess(street = "overwritten")
            .andExpect(status().isBadRequest)

        assertThat(streetOf(caseId)).isEqualTo("main")
        assertThat(applicationEvents.stream(DocumentModifiedEvent::class.java).count()).isEqualTo(0L)
        assertThat(processesStartedFor(caseId)).isEqualTo(0L)
    }

    @Test
    @WithMockUser(username = "user@ritense.com", authorities = [USER, EDITABLE_CASE_MODIFIER, PROCESS_STARTER])
    fun `should check a conditional modify permission against the case before the change`() {
        modifyDocumentAndStartProcess(street = "editable")
            .andExpect(status().isBadRequest)

        assertThat(streetOf(caseId)).isEqualTo("main")
        assertThat(processesStartedFor(caseId)).isEqualTo(0L)
    }

    @Test
    @WithMockUser(username = "user@ritense.com", authorities = [USER, CASE_MODIFIER])
    fun `should not start the process or change the case when the user may not start the process`() {
        modifyDocumentAndStartProcess(street = "overwritten")
            .andExpect(status().isBadRequest)

        assertThat(streetOf(caseId)).isEqualTo("main")
        assertThat(applicationEvents.stream(DocumentModifiedEvent::class.java).count()).isEqualTo(0L)
        assertThat(processesStartedFor(caseId)).isEqualTo(0L)
    }

    @Test
    @WithMockUser(username = "user@ritense.com", authorities = [USER, CASE_MODIFIER, PROCESS_STARTER])
    fun `should modify the case and start the process when the user may do both`() {
        modifyDocumentAndStartProcess(street = "changed")
            .andExpect(status().isOk)

        assertThat(streetOf(caseId)).isEqualTo("changed")
        assertThat(processesStartedFor(caseId)).isEqualTo(1L)
    }

    @Test
    @WithMockUser(username = "user@ritense.com", authorities = [USER, EDITABLE_CASE_MODIFIER, PROCESS_STARTER])
    fun `should allow a conditional modify permission that the case meets before the change`() {
        val editableCaseId = createCase(street = "editable")

        modifyDocumentAndStartProcess(street = "changed", documentId = editableCaseId)
            .andExpect(status().isOk)

        assertThat(streetOf(editableCaseId)).isEqualTo("changed")
        assertThat(processesStartedFor(editableCaseId)).isEqualTo(1L)
    }

    private fun modifyDocumentAndStartProcess(street: String, documentId: UUID = caseId) = mockMvc.perform(
        post("/api/v1/process-document/operation/modify-document-and-start-process")
            .contentType(APPLICATION_JSON)
            .content(
                """
                {
                    "processDefinitionKey": "single-user-task-process",
                    "request": {
                        "documentId": "$documentId",
                        "content": { "street": "$street", "houseNumber": 1 }
                    }
                }
                """.trimIndent()
            )
    )

    private fun createCase(street: String): UUID = checkNotNull(transactionTemplate.execute {
        runWithoutAuthorization {
            documentService.createDocument(
                NewDocumentRequest(
                    "house",
                    "house",
                    "1.0.0",
                    objectMapper.readTree("""{ "street": "$street", "houseNumber": 1 }""")
                )
            ).resultingDocument().orElseThrow().id().id
        }
    })

    private fun streetOf(documentId: UUID): String = runWithoutAuthorization {
        documentService.get(documentId.toString())
    }.content().asJson().path("street").stringValue()

    private fun processesStartedFor(documentId: UUID) =
        runtimeService.createProcessInstanceQuery().processInstanceBusinessKey(documentId.toString()).count()

    companion object {
        private const val CASE_MODIFIER = "ROLE_CASE_MODIFIER"
        private const val EDITABLE_CASE_MODIFIER = "ROLE_EDITABLE_CASE_MODIFIER"
        private const val PROCESS_STARTER = "ROLE_PROCESS_STARTER"
    }
}
