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

package com.ritense.processdocument.migration

import com.fasterxml.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.document.service.DocumentService
import com.ritense.processdocument.BaseIntegrationTest
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.RuntimeService
import org.operaton.bpm.engine.repository.ProcessDefinition
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Transactional
class CaseUndeployedRunningProcessResolverIntTest : BaseIntegrationTest() {

    @Autowired
    lateinit var resolver: CaseUndeployedRunningProcessResolver

    @Autowired
    lateinit var repositoryService: RepositoryService

    @Autowired
    lateinit var runtimeService: RuntimeService

    @Autowired
    lateinit var documentService: DocumentService

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @Test
    fun `returns a process the source's cases run although the source does not deploy it`() {
        val legacy = deployLegacy()
        runtimeService.startProcessInstanceById(legacy.id, createDocumentId("house"))

        assertThat(resolver.resolveUndeployedRunningProcesses(HOUSE)).containsEntry(LEGACY_KEY, legacy.id)
    }

    @Test
    fun `returns the newest definition a key runs on`() {
        val older = deployLegacy()
        val newer = deployLegacy()
        deployLegacy() // deployed, but nothing runs it
        val caseId = createDocumentId("house")
        runtimeService.startProcessInstanceById(newer.id, caseId)
        runtimeService.startProcessInstanceById(older.id, caseId)

        assertThat(resolver.resolveUndeployedRunningProcesses(HOUSE)).containsEntry(LEGACY_KEY, newer.id)
    }

    @Test
    fun `leaves out the processes the source deploys`() {
        val deployed = repositoryService.createProcessDefinitionQuery()
            .processDefinitionKey("single-user-task-process")
            .versionTag("CD:house:1.0.0")
            .singleResult()
        runtimeService.startProcessInstanceById(deployed.id, createDocumentId("house"))

        assertThat(resolver.resolveUndeployedRunningProcesses(HOUSE)).doesNotContainKey("single-user-task-process")
    }

    @Test
    fun `leaves out processes run by cases of another case definition`() {
        runtimeService.startProcessInstanceById(deployLegacy().id, createDocumentId("museum"))

        assertThat(resolver.resolveUndeployedRunningProcesses(HOUSE)).doesNotContainKey(LEGACY_KEY)
    }

    @Test
    fun `leaves out processes whose business key is not a case`() {
        runtimeService.startProcessInstanceById(deployLegacy().id, UUID.randomUUID().toString())

        assertThat(resolver.resolveUndeployedRunningProcesses(HOUSE)).doesNotContainKey(LEGACY_KEY)
    }

    @Test
    fun `leaves out a process that is deployed but not running`() {
        deployLegacy()
        createDocumentId("house")

        assertThat(resolver.resolveUndeployedRunningProcesses(HOUSE)).doesNotContainKey(LEGACY_KEY)
    }

    private fun createDocumentId(caseKey: String) = runWithoutAuthorization {
        documentService.createDocument(
            NewDocumentRequest(caseKey, caseKey, "1.0.0", objectMapper.readTree("""{"street": "aStreet"}"""))
        ).resultingDocument().orElseThrow()
    }.id().toString()

    private fun deployLegacy(): ProcessDefinition {
        val deployment = repositoryService.createDeployment()
            .addClasspathResource("migration/legacy-global-process.bpmn")
            .deploy()
        return repositoryService.createProcessDefinitionQuery()
            .deploymentId(deployment.id)
            .singleResult()
    }

    private companion object {
        const val LEGACY_KEY = "legacy-global-process"
        val HOUSE = CaseDefinitionId("house", "1.0.0")
    }
}
