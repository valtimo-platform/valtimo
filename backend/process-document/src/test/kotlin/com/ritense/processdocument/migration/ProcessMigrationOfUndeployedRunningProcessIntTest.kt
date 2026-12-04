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
import com.ritense.case_.service.migration.MigrationSuggestionService
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.document.service.DocumentService
import com.ritense.processdocument.BaseIntegrationTest
import com.ritense.processdocument.domain.ProcessDefinitionCaseDefinition
import com.ritense.processdocument.domain.ProcessDefinitionCaseDefinitionId
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.processdocument.repository.ProcessDefinitionCaseDefinitionRepository
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.RuntimeService
import org.operaton.bpm.engine.repository.ProcessDefinition
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

/** A process a case runs although its case definition version does not deploy it — the pre-13 global subprocess left behind by the upgrade. */
@Transactional
class ProcessMigrationOfUndeployedRunningProcessIntTest : BaseIntegrationTest() {

    @Autowired
    lateinit var repositoryService: RepositoryService

    @Autowired
    lateinit var runtimeService: RuntimeService

    @Autowired
    lateinit var documentService: DocumentService

    @Autowired
    lateinit var processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository

    @Autowired
    lateinit var migrationSuggestionService: MigrationSuggestionService

    @Autowired
    lateinit var entityManager: EntityManager

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @Test
    fun `saving a plan accepts a process the source's cases still run although the source does not deploy it`() {
        val globalDefinition = deploy()
        runtimeService.startProcessInstanceById(globalDefinition.id, createDocumentId("house"))
        assertThat(linkedKeysOf(SOURCE)).doesNotContain(LEGACY_KEY)
        linkToTarget(deploy())

        val problems = migrationSuggestionService.findPlanProblems(TARGET, planMigratingTheLegacyProcess())

        assertThat(problems).isEmpty()
    }

    @Test
    fun `saving a plan still refuses a process no case of the source runs`() {
        val globalDefinition = deploy()
        runtimeService.startProcessInstanceById(globalDefinition.id, createDocumentId("museum"))
        linkToTarget(deploy())

        val problems = migrationSuggestionService.findPlanProblems(TARGET, planMigratingTheLegacyProcess())

        assertThat(problems).anySatisfy { assertThat(it).contains("'$LEGACY_KEY' is not a process of '$SOURCE'") }
    }

    private fun planMigratingTheLegacyProcess() = objectMapper.readTree(
        """
        {
          "source": {"key": "${SOURCE.key}", "versionTag": "${SOURCE.versionTag}"},
          "processMigration": [
            {"sourceProcessDefinitionKey": "$LEGACY_KEY", "targetProcessDefinitionKey": "$LEGACY_KEY"}
          ]
        }
        """.trimIndent()
    )

    private fun linkToTarget(definition: ProcessDefinition) {
        processDefinitionCaseDefinitionRepository.saveAndFlush(
            ProcessDefinitionCaseDefinition(
                ProcessDefinitionCaseDefinitionId(ProcessDefinitionId(definition.id), TARGET)
            )
        )
        // Re-reads the formula-backed process key.
        entityManager.clear()
    }

    private fun linkedKeysOf(caseDefinitionId: CaseDefinitionId) =
        processDefinitionCaseDefinitionRepository.findByIdCaseDefinitionId(caseDefinitionId)
            .mapNotNull { it.processDefinitionKey }

    private fun createDocumentId(caseKey: String) = runWithoutAuthorization {
        documentService.createDocument(
            NewDocumentRequest(caseKey, caseKey, "1.0.0", objectMapper.readTree("""{"street": "aStreet"}"""))
        ).resultingDocument().orElseThrow()
    }.id().toString()

    private fun deploy(): ProcessDefinition {
        val deployment = repositoryService.createDeployment()
            .addClasspathResource("migration/legacy-global-process.bpmn")
            .deploy()
        return repositoryService.createProcessDefinitionQuery()
            .deploymentId(deployment.id)
            .singleResult()
    }

    private companion object {
        const val LEGACY_KEY = "legacy-global-process"
        val SOURCE = CaseDefinitionId("house", "1.0.0")
        val TARGET = CaseDefinitionId("notahouse", "1.0.0")
    }
}
