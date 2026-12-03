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
import com.fasterxml.jackson.databind.node.ObjectNode
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.buildingblock.BaseIntegrationTest
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinition
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinitionId
import com.ritense.buildingblock.domain.definition.BuildingBlockDefinition
import com.ritense.buildingblock.domain.instance.BuildingBlockInstance
import com.ritense.buildingblock.repository.BuildingBlockInstanceRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.case_.domain.migration.CaseMigrationStatus
import com.ritense.case_.service.migration.CaseMigrationService
import com.ritense.case_.service.migration.MigrationPlanImporter
import com.ritense.document.domain.impl.JsonSchema
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinition
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinitionId
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.document.repository.impl.JsonSchemaDocumentDefinitionRepository
import com.ritense.document.service.DocumentService
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.processdocument.domain.impl.OperatonProcessInstanceId
import com.ritense.processdocument.service.ProcessDocumentAssociationService
import com.ritense.valtimo.contract.blueprint.migration.BlueprintMigrationId
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valueresolver.ValueResolverService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.RuntimeService
import org.operaton.bpm.engine.TaskService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime
import java.util.UUID

/** A running case → A → B → B1/B2 tree that becomes case → block A → block B, with B1/B2 left plain sub-processes of block B. */
class NestedBuildingBlockAdoptionIT @Autowired constructor(
    private val migrationPlanImporter: MigrationPlanImporter,
    private val caseMigrationService: CaseMigrationService,
    private val buildingBlockInstanceRepository: BuildingBlockInstanceRepository,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val documentDefinitionRepository: JsonSchemaDocumentDefinitionRepository,
    private val documentService: DocumentService,
    private val processDocumentAssociationService: ProcessDocumentAssociationService,
    private val valueResolverService: ValueResolverService,
    private val runtimeService: RuntimeService,
    private val repositoryService: RepositoryService,
    private val taskService: TaskService,
    private val transactionTemplate: TransactionTemplate,
    private val objectMapper: ObjectMapper,
) : BaseIntegrationTest() {

    /** Sibling ITs `deleteAll()` these tables; the deployments themselves survive. */
    @BeforeEach
    fun restoreFixtureRows() {
        listOf(V1 to "1-0-0", V2 to "2-0-0").forEach { (version, folder) ->
            documentDefinitionRepository.saveIfAbsent(
                JsonSchemaDocumentDefinitionId.forCase(CASE_KEY, version),
                "/config/case/$CASE_KEY/$folder/document/definition/$CASE_KEY.schema.document-definition.json",
            )
        }
        mapOf(
            BLOCK_A to listOf(PROCESS_A),
            BLOCK_B to listOf(PROCESS_B, PROCESS_B1, PROCESS_B2),
        ).forEach { (block, processKeys) ->
            documentDefinitionRepository.saveIfAbsent(
                JsonSchemaDocumentDefinitionId.forBuildingBlock(block.key, block),
                "/config/building-block/${block.key}/1-0-0/document/definition/${block.key}.schema.document-definition.json",
            )
            if (buildingBlockDefinitionRepository.findById(block).isEmpty) {
                buildingBlockDefinitionRepository.saveAndFlush(
                    BuildingBlockDefinition(
                        id = block,
                        name = block.key,
                        createdBy = "tester",
                        createdDate = LocalDateTime.now(),
                        basedOnVersionTag = null,
                    )
                )
            }
            processKeys.forEachIndexed { index, processKey ->
                val link = ProcessDefinitionBuildingBlockDefinitionId(
                    ProcessDefinitionId.of(processDefinitionId(processKey, blockTag(block))), block
                )
                if (processDefinitionBuildingBlockDefinitionRepository.findById(link).isEmpty) {
                    processDefinitionBuildingBlockDefinitionRepository.saveAndFlush(
                        ProcessDefinitionBuildingBlockDefinition(link, main = index == 0)
                    )
                }
            }
        }
    }

    @AfterEach
    fun removeWhatThisTestLeftBehind() {
        runWithoutAuthorization {
            runtimeService.createProcessInstanceQuery()
                .processDefinitionKey(MAIN_PROCESS)
                .list()
                .forEach { instance ->
                    runCatching {
                        runtimeService.deleteProcessInstance(
                            instance.processInstanceId, "fixture cleanup", true, true, true, false
                        )
                    }
                }
            // Nested block first — its row goes with its parent's.
            buildingBlockInstanceRepository.findAll()
                .filter { it.definition.id in setOf(BLOCK_A, BLOCK_B) }
                .sortedByDescending { it.parentBuildingBlockInstanceId != null }
                .forEach { buildingBlockInstanceRepository.deleteById(it.id) }
            caseMigrationService.deletePlan(PLAN_ID)
        }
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
    fun `plain sub-processes below a nested block are taken over by that block`() {
        val caseDocumentId = startCaseOnVersionOne()

        deployPlan(withProcessMigrationRows = false)
        migrate()

        val blockB = instanceOf(caseDocumentId, BLOCK_B)
        listOf(PROCESS_B1, PROCESS_B2).forEach { processKey ->
            val processInstance = runningChildOf(blockB, processKey)
            assertThat(processInstance.businessKey)
                .describedAs("business key of '$processKey'")
                .isEqualTo(blockB.documentId.toString())
            assertThat(associatedDocumentIdOf(processInstance.processInstanceId))
                .describedAs("document associated with '$processKey'")
                .isEqualTo(blockB.documentId)
            assertThat(processInstance.processDefinitionId)
                .describedAs("deployment '$processKey' runs on")
                .isEqualTo(processDefinitionId(processKey, blockTag(BLOCK_B)))
        }
    }

    @Test
    fun `a nested block whose entry names its processes keeps syncing to its caller`() {
        val caseDocumentId = startCaseOnVersionOne()

        deployPlan(withProcessMigrationRows = true)
        migrate()

        val blockA = instanceOf(caseDocumentId, BLOCK_A)
        val blockB = instanceOf(caseDocumentId, BLOCK_B)
        assertThat(blockB.callerProcessDefinitionId)
            .isEqualTo(processDefinitionId(PROCESS_A, blockTag(BLOCK_A)))

        // What a task form does: write to the task's document, then complete the task.
        listOf(PROCESS_B1 to "beoordelingB1", PROCESS_B2 to "beoordelingB2").forEach { (processKey, field) ->
            val processInstance = runningChildOf(blockB, processKey)
            runWithoutAuthorization {
                valueResolverService.handleValues(
                    UUID.fromString(processInstance.businessKey), mapOf("doc:/$field" to "via $processKey")
                )
                taskService.complete(
                    taskService.createTaskQuery().processInstanceId(processInstance.processInstanceId).singleResult().id
                )
            }
        }

        val expected = mapOf(
            "beoordelingB1" to "via $PROCESS_B1",
            "beoordelingB2" to "via $PROCESS_B2",
            "bStatus" to "afgerond",
        )
        listOf("block B" to blockB.documentId, "block A" to blockA.documentId, "case" to caseDocumentId)
            .forEach { (owner, documentId) ->
                val content = contentOf(documentId)
                expected.forEach { (field, value) ->
                    assertThat(content.path(field).asText(null))
                        .describedAs("'$field' in the $owner document")
                        .isEqualTo(value)
                }
            }
    }

    private fun startCaseOnVersionOne(): UUID {
        val caseDocumentId = runWithoutAuthorization {
            documentService.createDocument(
                NewDocumentRequest(
                    CASE_KEY,
                    V1.key,
                    V1.versionTag.toString(),
                    JsonNodeFactory.instance.objectNode().put("onderwerp", "voor de migratie"),
                )
            ).resultingDocument().orElseThrow().id().id
        }
        runWithoutAuthorization {
            runtimeService.startProcessInstanceById(
                processDefinitionId(MAIN_PROCESS, CASE_TAG),
                caseDocumentId.toString(),
            )
        }
        assertThat(
            taskService.createTaskQuery().processInstanceBusinessKey(caseDocumentId.toString()).list()
                .map { it.taskDefinitionKey }
        ).containsExactly("BeoordelenTask", "BeoordelenTask")
        return caseDocumentId
    }

    @Test
    fun `a declared block the plan leaves out follows its adopted parent`() {
        val caseDocumentId = startCaseOnVersionOne()

        deployPlan(withProcessMigrationRows = false, withEntryForBlockB = false)
        migrate()

        val blockA = instanceOf(caseDocumentId, BLOCK_A)
        val processB = runningChildOf(blockA, PROCESS_B)
        val below = listOf(PROCESS_B1, PROCESS_B2).map { processKey ->
            runtimeService.createProcessInstanceQuery()
                .superProcessInstanceId(processB.processInstanceId)
                .processDefinitionKey(processKey)
                .singleResult()
        }
        (listOf(processB) + below).forEach { processInstance ->
            val processKey = repositoryService.getProcessDefinition(processInstance.processDefinitionId).key
            assertThat(processInstance.businessKey)
                .describedAs("business key of '$processKey'")
                .isEqualTo(blockA.documentId.toString())
            assertThat(associatedDocumentIdOf(processInstance.processInstanceId))
                .describedAs("document associated with '$processKey'")
                .isEqualTo(blockA.documentId)
        }
    }

    private fun deployPlan(withProcessMigrationRows: Boolean, withEntryForBlockB: Boolean = true) {
        fun rows(vararg processKeys: String) =
            if (withProcessMigrationRows) processKeys.map { processRow(it) } else emptyList()

        // Block A renames the call activity to B, so its entry always needs a row.
        val blockARow = processRow(PROCESS_A, mapActivities = mapOf("CallB" to "CallBouwsteenB"))

        val plan = mapOf(
            "title" to "Sub-process tree becomes nested building blocks",
            "key" to PLAN_KEY,
            "source" to mapOf("key" to CASE_KEY, "versionTag" to "1.0.0"),
            "migrationTriggers" to mapOf("triggeredByButton" to true),
            "conditions" to emptyList<Any>(),
            "dataMigration" to emptyList<Any>(),
            "processMigration" to listOf(processRow(MAIN_PROCESS)),
            "addBuildingBlock" to listOfNotNull(
                addBuildingBlockEntry(BLOCK_A, listOf(blockARow)),
                if (withEntryForBlockB) addBuildingBlockEntry(BLOCK_B, rows(PROCESS_B, PROCESS_B1, PROCESS_B2)) else null,
            ),
        )
        migrationPlanImporter.deploy(V2, objectMapper.valueToTree<ObjectNode>(plan))
    }

    private fun addBuildingBlockEntry(block: BuildingBlockDefinitionId, processMigration: List<Map<String, Any>>) =
        mapOf(
            "buildingBlockKey" to block.key,
            "buildingBlockVersionTag" to block.versionTag.toString(),
            "dataMigration" to listOf(mapOf("target" to "doc:/onderwerp", "source" to "doc:/onderwerp")),
            "processMigration" to processMigration,
        )

    private fun processRow(processKey: String, mapActivities: Map<String, String> = emptyMap()) = mapOf(
        "sourceProcessDefinitionKey" to processKey,
        "targetProcessDefinitionKey" to processKey,
        "mapActivities" to mapActivities,
        "setProcessVariables" to emptyList<Any>(),
        "skipCustomListeners" to false,
        "skipIoMappings" to false,
    )

    private fun migrate() {
        caseMigrationService.startMigration(PLAN_ID)
        val status = caseMigrationService.getStatus(PLAN_ID)
        assertThat(status.errors).describedAs("migration errors").isEmpty()
        assertThat(status.status).isEqualTo(CaseMigrationStatus.COMPLETED)
    }

    private fun instanceOf(caseDocumentId: UUID, block: BuildingBlockDefinitionId): BuildingBlockInstance =
        transactionTemplate.execute {
            buildingBlockInstanceRepository.findAll()
                .single { it.caseDocumentId == caseDocumentId && it.definition.id == block }
        }!!

    private fun runningChildOf(parent: BuildingBlockInstance, processKey: String) =
        runtimeService.createProcessInstanceQuery()
            .superProcessInstanceId(parent.processInstanceId!!)
            .processDefinitionKey(processKey)
            .singleResult()

    private fun associatedDocumentIdOf(processInstanceId: String): UUID? = runWithoutAuthorization {
        processDocumentAssociationService.findProcessDocumentInstance(OperatonProcessInstanceId(processInstanceId))
            .map { UUID.fromString(it.processDocumentInstanceId().documentId().toString()) }
            .orElse(null)
    }

    private fun contentOf(documentId: UUID) = runWithoutAuthorization {
        documentService.get(documentId.toString()).content().asJson()
    }

    private fun processDefinitionId(processDefinitionKey: String, versionTag: String): String =
        repositoryService.createProcessDefinitionQuery()
            .processDefinitionKey(processDefinitionKey)
            .versionTag(versionTag)
            .singleResult()
            .id

    private fun blockTag(block: BuildingBlockDefinitionId) = "BB:${block.key}:${block.versionTag}"

    private companion object {
        const val CASE_KEY = "geneste-bouwsteen-migratie"
        const val MAIN_PROCESS = "gbm-hoofdproces"
        const val PROCESS_A = "gbm-a"
        const val PROCESS_B = "gbm-b"
        const val PROCESS_B1 = "gbm-b1"
        const val PROCESS_B2 = "gbm-b2"
        const val PLAN_KEY = "gbm-naar-geneste-bouwstenen"

        val V1 = CaseDefinitionId.of(CASE_KEY, "1.0.0")
        val V2 = CaseDefinitionId.of(CASE_KEY, "2.0.0")
        val BLOCK_A = BuildingBlockDefinitionId.of("gbm-bouwsteen-a", "1.0.0")
        val BLOCK_B = BuildingBlockDefinitionId.of("gbm-bouwsteen-b", "1.0.0")
        val PLAN_ID = BlueprintMigrationId.from(V2, PLAN_KEY)

        const val CASE_TAG = "CD:$CASE_KEY:1.0.0"
    }
}
