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

package com.ritense.buildingblock.service.migration

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.buildingblock.BaseIntegrationTest
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinition
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinitionId
import com.ritense.buildingblock.domain.definition.BuildingBlockDefinition
import com.ritense.buildingblock.repository.BuildingBlockInstanceRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.case_.domain.migration.CaseMigrationStatus
import com.ritense.case_.service.migration.CaseMigrationService
import com.ritense.case_.service.migration.MigrationPlanImporter
import com.ritense.case_.service.migration.MigrationSuggestionService
import com.ritense.document.domain.impl.JsonSchema
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinition
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinitionId
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.document.repository.impl.JsonSchemaDocumentDefinitionRepository
import com.ritense.document.service.DocumentService
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.valtimo.contract.blueprint.migration.BlueprintMigrationId
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.RuntimeService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime
import java.util.UUID

/** A case upgraded from before 13 still runs a global process its own version never deployed; a plan hands that process to a building block. */
class LegacyGlobalProcessIntoBuildingBlockIT @Autowired constructor(
    private val migrationSuggestionService: MigrationSuggestionService,
    private val migrationPlanImporter: MigrationPlanImporter,
    private val caseMigrationService: CaseMigrationService,
    private val buildingBlockInstanceRepository: BuildingBlockInstanceRepository,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val documentDefinitionRepository: JsonSchemaDocumentDefinitionRepository,
    private val documentService: DocumentService,
    private val runtimeService: RuntimeService,
    private val repositoryService: RepositoryService,
    private val transactionTemplate: TransactionTemplate,
    private val objectMapper: ObjectMapper,
) : BaseIntegrationTest() {

    private var legacyDeploymentId: String? = null

    /** Same restore as [SubprocessRelocatedIntoBuildingBlockIT.restoreFixtureRows]: sibling ITs clear these tables. */
    @BeforeEach
    fun restoreFixtureRowsAndDeployTheLegacyProcess() {
        listOf(V1 to "1-0-0", V2 to "2-0-0").forEach { (version, folder) ->
            documentDefinitionRepository.saveIfAbsent(
                JsonSchemaDocumentDefinitionId.forCase(CASE_KEY, version),
                "/config/case/$CASE_KEY/$folder/document/definition/$CASE_KEY.schema.document-definition.json",
            )
        }
        documentDefinitionRepository.saveIfAbsent(
            JsonSchemaDocumentDefinitionId.forBuildingBlock(BLOCK.key, BLOCK),
            "/config/building-block/${BLOCK.key}/1-0-0/document/definition/${BLOCK.key}.schema.document-definition.json",
        )
        if (buildingBlockDefinitionRepository.findById(BLOCK).isEmpty) {
            buildingBlockDefinitionRepository.saveAndFlush(
                BuildingBlockDefinition(
                    id = BLOCK,
                    name = BLOCK.key,
                    createdBy = "tester",
                    createdDate = LocalDateTime.now(),
                    basedOnVersionTag = null,
                )
            )
        }
        val link = ProcessDefinitionBuildingBlockDefinitionId(ProcessDefinitionId.of(blockProcessDefinitionId()), BLOCK)
        if (processDefinitionBuildingBlockDefinitionRepository.findById(link).isEmpty) {
            processDefinitionBuildingBlockDefinitionRepository.saveAndFlush(
                ProcessDefinitionBuildingBlockDefinition(link, main = true)
            )
        }

        legacyDeploymentId = repositoryService.createDeployment()
            .addClasspathResource("bpmn/$LEGACY_PROCESS.bpmn")
            .deploy()
            .id
    }

    /** Operaton tables are never reset, so a leftover instance or deployment leaks into sibling ITs. */
    @AfterEach
    fun removeWhatThisTestLeftBehind() {
        runWithoutAuthorization {
            listOf(LEGACY_PROCESS, BLOCK_PROCESS).forEach { processDefinitionKey ->
                runtimeService.createProcessInstanceQuery()
                    .processDefinitionKey(processDefinitionKey)
                    .list()
                    .forEach { instance ->
                        runCatching {
                            runtimeService.deleteProcessInstance(
                                instance.processInstanceId, "fixture cleanup", true, true, true, false
                            )
                        }
                    }
            }
            buildingBlockInstanceRepository.deleteAll(
                buildingBlockInstanceRepository.findAll().filter { it.definition.id == BLOCK }
            )
            caseMigrationService.deletePlan(PLAN_ID)
        }
        legacyDeploymentId?.let { repositoryService.deleteDeployment(it, true) }
    }

    private fun JsonSchemaDocumentDefinitionRepository.saveIfAbsent(
        id: JsonSchemaDocumentDefinitionId,
        schemaResource: String,
    ) {
        if (findById(id).isEmpty) {
            val schema = checkNotNull(javaClass.getResource(schemaResource)) { "No $schemaResource" }.readText()
            saveAndFlush(JsonSchemaDocumentDefinition(id, JsonSchema.fromString(schema)))
        }
    }

    @Test
    fun `saving a plan accepts a building block taking over a process the source's cases still run outside the source`() {
        startLegacyProcessOnACaseOfVersionOne()

        val problems = migrationSuggestionService.findPlanProblems(V2, plan())

        assertThat(problems).isEmpty()
    }

    @Test
    fun `the saved plan moves the legacy process into the building block`() {
        val caseDocumentId = startLegacyProcessOnACaseOfVersionOne()

        migrationPlanImporter.deploy(V2, plan())
        caseMigrationService.startMigration(PLAN_ID)

        val status = caseMigrationService.getStatus(PLAN_ID)
        assertThat(status.status).isEqualTo(CaseMigrationStatus.COMPLETED)
        assertThat(status.errors).isEmpty()
        val instance = transactionTemplate.execute {
            buildingBlockInstanceRepository.findAll().single { it.caseDocumentId == caseDocumentId }
        }!!
        val migrated = runtimeService.createProcessInstanceQuery()
            .processInstanceId(instance.processInstanceId!!)
            .singleResult()
        assertThat(migrated.processDefinitionId).isEqualTo(blockProcessDefinitionId())
        assertThat(migrated.businessKey).isEqualTo(instance.documentId.toString())
    }

    private fun startLegacyProcessOnACaseOfVersionOne(): UUID {
        val caseDocumentId = runWithoutAuthorization {
            documentService.createDocument(
                NewDocumentRequest(
                    CASE_KEY,
                    V1.key,
                    V1.versionTag.toString(),
                    JsonNodeFactory.instance.objectNode().put("onderwerp", "van voor de upgrade"),
                )
            ).resultingDocument().orElseThrow().id().id
        }
        runWithoutAuthorization {
            runtimeService.startProcessInstanceByKey(LEGACY_PROCESS, caseDocumentId.toString())
        }
        return caseDocumentId
    }

    private fun plan() = objectMapper.readTree(
        """
        {
          "key": "$PLAN_KEY",
          "source": {"key": "$CASE_KEY", "versionTag": "${V1.versionTag}"},
          "migrationTriggers": {"triggeredByButton": true},
          "conditions": [],
          "addBuildingBlock": [
            {
              "buildingBlockKey": "${BLOCK.key}",
              "buildingBlockVersionTag": "${BLOCK.versionTag}",
              "processMigration": [
                {
                  "sourceProcessDefinitionKey": "$LEGACY_PROCESS",
                  "targetProcessDefinitionKey": "$BLOCK_PROCESS",
                  "mapActivities": {"legacy_task": "task_1"}
                }
              ]
            }
          ]
        }
        """.trimIndent()
    )

    private fun blockProcessDefinitionId(): String =
        repositoryService.createProcessDefinitionQuery()
            .processDefinitionKey(BLOCK_PROCESS)
            .versionTag(BLOCK_TAG)
            .singleResult()
            .id

    private companion object {
        const val CASE_KEY = "subproces-naar-bouwsteen"
        const val LEGACY_PROCESS = "snb-legacy-subproces"
        const val BLOCK_PROCESS = "snb-behandeling"
        const val PLAN_KEY = "snb-legacy-naar-bouwsteen"

        val V1 = CaseDefinitionId.of(CASE_KEY, "1.0.0")
        val V2 = CaseDefinitionId.of(CASE_KEY, "2.0.0")
        val BLOCK = BuildingBlockDefinitionId.of("snb-behandeling-bouwsteen", "1.0.0")
        val PLAN_ID = BlueprintMigrationId.from(V2, PLAN_KEY)

        const val BLOCK_TAG = "BB:snb-behandeling-bouwsteen:1.0.0"
    }
}
