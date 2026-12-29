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

package com.ritense.buildingblock.web.rest

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.buildingblock.BaseIntegrationTest
import com.ritense.buildingblock.domain.migration.AddBuildingBlockConfiguration
import com.ritense.buildingblock.domain.migration.AddBuildingBlockInstruction
import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.repository.AddBuildingBlockConfigurationRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.case_.domain.definition.CaseDefinition
import com.ritense.case_.domain.migration.CaseDefinitionMigration
import com.ritense.case_.repository.CaseDefinitionMigrationRepository
import com.ritense.case_.repository.CaseDefinitionRepository
import com.ritense.buildingblock.service.BuildingBlockDecisionService
import com.ritense.buildingblock.service.BuildingBlockFormDefinitionService
import com.ritense.buildingblock.web.rest.dto.CreateBuildingBlockDefinitionDto
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinitionId
import com.ritense.document.repository.impl.JsonSchemaDocumentDefinitionRepository
import com.ritense.form.domain.FormProcessLink
import com.ritense.form.exception.FormDefinitionInUseException
import com.ritense.form.listener.FormBuildingBlockEventListener
import com.ritense.form.repository.FormDefinitionRepository
import com.ritense.formflow.domain.definition.FormFlowDefinition
import com.ritense.formflow.domain.definition.FormFlowDefinitionId
import com.ritense.formflow.repository.FormFlowDefinitionRepository
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.repository.ProcessLinkRepository
import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.valtimo.contract.blueprint.migration.BlueprintMigrationId
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.contract.event.BuildingBlockDefinitionPreDeleteEvent
import com.ritense.valtimo.contract.process.ProcessConstants.OPERATON_BUILDING_BLOCK_DEFINITION_VERSION_TAG_PREFIX
import com.ritense.valtimo.service.OperatonProcessService
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.model.bpmn.Bpmn
import org.semver4j.Semver
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.transaction.annotation.Transactional
import java.io.ByteArrayInputStream
import java.time.LocalDateTime
import java.util.UUID

@Transactional
class BuildingBlockDefinitionDeletionIT @Autowired constructor(
    private val mockMvc: MockMvc,
    private val entityManager: EntityManager,
    private val repositoryService: RepositoryService,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val buildingBlockDecisionService: BuildingBlockDecisionService,
    private val buildingBlockFormDefinitionService: BuildingBlockFormDefinitionService,
    private val formDefinitionRepository: FormDefinitionRepository,
    private val formFlowDefinitionRepository: FormFlowDefinitionRepository,
    private val jsonSchemaDocumentDefinitionRepository: JsonSchemaDocumentDefinitionRepository,
    private val operatonProcessService: OperatonProcessService,
    private val processLinkRepository: ProcessLinkRepository,
    private val caseDefinitionRepository: CaseDefinitionRepository,
    private val caseDefinitionMigrationRepository: CaseDefinitionMigrationRepository,
    private val addBuildingBlockConfigurationRepository: AddBuildingBlockConfigurationRepository,
    private val formBuildingBlockEventListener: FormBuildingBlockEventListener,
) : BaseIntegrationTest() {

    @Test
    @WithMockUser
    fun `should delete a draft version together with its content`() {
        val id = createDefinitionWithContent()

        deleteAndAssertContentGone(id)
    }

    @Test
    @WithMockUser
    fun `should delete a final version together with its content`() {
        val id = createDefinitionWithContent()
        runWithoutAuthorization { buildingBlockManagementService.finalize(id.key, id.versionTag.toString()) }

        deleteAndAssertContentGone(id)
    }

    @Test
    @WithMockUser
    fun `should leave the content of other versions alone`() {
        val deleted = createDefinitionWithContent()
        val kept = createDefinitionWithContent()

        deleteAndAssertContentGone(deleted)

        assertContent(kept, present = true)
    }

    @Test
    @WithMockUser
    fun `should delete the superseded processes of a draft version`() {
        val id = createDefinitionWithContent()
        val deploymentIds = reuploadMainProcess(id, times = 2)
        assertThat(processDefinitionCount("DETACHED:BB:$id")).isEqualTo(2)

        deleteAndAssertContentGone(id)

        assertThat(processDefinitionCount("DETACHED:BB:$id")).isZero()
        assertThat(deploymentIds).allSatisfy {
            assertThat(repositoryService.createDeploymentQuery().deploymentId(it).count()).isZero()
        }
    }

    @Test
    @WithMockUser
    fun `should delete the superseded processes of a final version`() {
        val id = createDefinitionWithContent()
        reuploadMainProcess(id, times = 2)
        runWithoutAuthorization { buildingBlockManagementService.finalize(id.key, id.versionTag.toString()) }

        deleteAndAssertContentGone(id)

        assertThat(processDefinitionCount("DETACHED:BB:$id")).isZero()
    }

    @Test
    @WithMockUser
    fun `should delete an old unprefixed superseded process when no case definition shares the key`() {
        val id = createDefinitionWithContent()
        deployProcess(versionTag = "DETACHED:$id")

        deleteAndAssertContentGone(id)

        assertThat(processDefinitionCount("DETACHED:$id")).isZero()
    }

    @Test
    @WithMockUser
    fun `should keep an old unprefixed superseded process when a case definition shares the key`() {
        val id = createDefinitionWithContent()
        saveCaseDefinition(CaseDefinitionId.of(id.key, "9.9.9"))
        deployProcess(versionTag = "DETACHED:$id")

        deleteAndAssertContentGone(id)

        assertThat(processDefinitionCount("DETACHED:$id")).isEqualTo(1)
    }

    @Test
    @WithMockUser
    fun `should keep the superseded processes of a case definition that shares the id`() {
        val id = createDefinitionWithContent()
        val caseDefinitionId = CaseDefinitionId.of(id.key, id.versionTag.toString())
        saveCaseDefinition(caseDefinitionId)
        val caseProcessKey = "case-process-${UUID.randomUUID().toString().take(8)}"
        runWithoutAuthorization {
            repeat(2) {
                operatonProcessService.deploy(
                    caseDefinitionId,
                    "$caseProcessKey.bpmn",
                    ByteArrayInputStream(bpmn(caseProcessKey, "Case process $it").toByteArray())
                )
            }
        }
        entityManager.flush()
        assertThat(processDefinitionCount("DETACHED:CD:$caseDefinitionId")).isEqualTo(1)

        deleteAndAssertContentGone(id)

        assertThat(processDefinitionCount("DETACHED:CD:$caseDefinitionId")).isEqualTo(1)
    }

    @Test
    @WithMockUser
    fun `should delete the links that an old case process without running cases holds to the version`() {
        val id = createDefinitionWithContent()
        val oldCaseProcessDefinitionId = deployProcess(versionTag = "DETACHED:CD:bb-case:1.0.0")
        val linkId = UUID.randomUUID()
        processLinkRepository.saveAndFlush(
            BuildingBlockProcessLink(
                id = linkId,
                processDefinitionId = oldCaseProcessDefinitionId,
                activityId = "callActivity",
                activityType = ActivityTypeWithEventName.CALL_ACTIVITY_START,
                buildingBlockDefinitionId = id,
                pluginConfigurationMappings = emptyMap(),
            )
        )

        deleteAndAssertContentGone(id)

        assertThat(processLinkRepository.existsById(linkId)).isFalse()
        assertThat(repositoryService.getProcessDefinition(oldCaseProcessDefinitionId)).isNotNull()
    }

    @Test
    @WithMockUser
    fun `should delete the form links that an old case process without running cases holds to the version`() {
        val id = createDefinitionWithContent()
        val formId = formDefinitionRepository.findAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag)
            .single().id!!
        val oldCaseProcessDefinitionId = deployProcess(versionTag = "DETACHED:CD:bb-case:1.0.0")
        val linkId = UUID.randomUUID()
        processLinkRepository.saveAndFlush(
            FormProcessLink(
                id = linkId,
                processDefinitionId = oldCaseProcessDefinitionId,
                activityId = "userTask",
                activityType = ActivityTypeWithEventName.USER_TASK_CREATE,
                formDefinitionId = formId,
            )
        )

        deleteAndAssertContentGone(id)

        assertThat(processLinkRepository.existsById(linkId)).isFalse()
        assertThat(repositoryService.getProcessDefinition(oldCaseProcessDefinitionId)).isNotNull()
    }

    @Test
    @WithMockUser
    fun `should delete the migration plans that target the version`() {
        val id = createDefinitionWithContent()
        val migrationId = BlueprintMigrationId.from(id, "to-deleted-version")
        caseDefinitionMigrationRepository.saveAndFlush(
            CaseDefinitionMigration(id = migrationId, sourceKey = id.key, sourceVersionTag = Semver("0.9.0"))
        )
        addBuildingBlockConfigurationRepository.saveAndFlush(
            AddBuildingBlockConfiguration(migrationId, listOf(AddBuildingBlockInstruction("nested-block", "1.0.0")))
        )

        deleteAndAssertContentGone(id)

        assertThat(caseDefinitionMigrationRepository.existsById(migrationId)).isFalse()
        assertThat(addBuildingBlockConfigurationRepository.existsById(migrationId)).isFalse()
    }

    @Test
    @WithMockUser
    fun `should refuse to delete a version that another building block's migration plan adds`() {
        val id = createDefinitionWithContent()
        val otherBlockId = BuildingBlockDefinitionId.of("other-${UUID.randomUUID().toString().take(8)}", "2.0.0")
        addBuildingBlockConfigurationRepository.saveAndFlush(
            AddBuildingBlockConfiguration(
                BlueprintMigrationId.from(otherBlockId, "add-nested"),
                listOf(AddBuildingBlockInstruction(id.key, id.versionTag.toString()))
            )
        )

        mockMvc.delete("/api/management/v1/building-block/{key}/version/{versionTag}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("MIGRATION_PLAN") }
                jsonPath("$.references[0].ownerType") { value("BUILDING_BLOCK") }
                jsonPath("$.references[0].ownerKey") { value(otherBlockId.key) }
                jsonPath("$.references[0].ownerVersionTag") { value("2.0.0") }
                jsonPath("$.references[0].migrationKey") { value("add-nested") }
            }

        assertContent(id, present = true)
    }

    @Test
    @WithMockUser
    fun `should refuse to delete forms that an external process link uses after the reference check`() {
        val id = createDefinitionWithContent()
        val formId = formDefinitionRepository.findAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag)
            .single().id!!
        processLinkRepository.saveAndFlush(
            FormProcessLink(
                id = UUID.randomUUID(),
                processDefinitionId = deployProcess(versionTag = null),
                activityId = "userTask",
                activityType = ActivityTypeWithEventName.USER_TASK_CREATE,
                formDefinitionId = formId,
            )
        )

        assertThrows<FormDefinitionInUseException> {
            formBuildingBlockEventListener.handleBuildingBlockDefinitionPreDeleteEvent(
                BuildingBlockDefinitionPreDeleteEvent(id)
            )
        }

        assertThat(formDefinitionRepository.existsById(formId)).isTrue()
    }

    private fun reuploadMainProcess(id: BuildingBlockDefinitionId, times: Int): List<String> {
        val deploymentIds = mutableListOf<String>()
        repeat(times) { upload ->
            val main = processDefinitionBuildingBlockDefinitionRepository.findByIdBuildingBlockDefinitionIdAndMain(id, true)!!
            val processDefinitionId = main.id.processDefinitionId.id
            val processDefinition = repositoryService.getProcessDefinition(processDefinitionId)
            deploymentIds += processDefinition.deploymentId
            runWithoutAuthorization {
                buildingBlockProcessService.deployProcessDefinitionAndProcessLinks(
                    id.key,
                    id.versionTag.toString(),
                    MockMultipartFile(
                        "file",
                        "${processDefinition.key}.bpmn",
                        "text/xml",
                        Bpmn.convertToString(
                            Bpmn.createExecutableProcess(processDefinition.key).name("Upload $upload")
                                .startEvent().endEvent().done()
                        ).toByteArray()
                    ),
                    emptyList(),
                    processDefinitionId,
                    true
                )
            }
            entityManager.flush()
            entityManager.clear()
        }
        return deploymentIds
    }

    private fun deployProcess(versionTag: String?): String {
        val processKey = "old-process-${UUID.randomUUID().toString().take(8)}"
        val deployment = repositoryService.createDeployment()
            .addString("$processKey.bpmn", bpmn(processKey, "Old process", versionTag))
            .deploy()
        return repositoryService.createProcessDefinitionQuery().deploymentId(deployment.id).singleResult()!!.id
    }

    private fun saveCaseDefinition(caseDefinitionId: CaseDefinitionId) {
        caseDefinitionRepository.saveAndFlush(
            CaseDefinition(id = caseDefinitionId, name = caseDefinitionId.key, createdDate = LocalDateTime.now())
        )
    }

    private fun processDefinitionCount(versionTag: String) =
        repositoryService.createProcessDefinitionQuery().versionTag(versionTag).count()

    private fun bpmn(processKey: String, name: String, versionTag: String? = null) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                     xmlns:operaton="http://operaton.org/schema/1.0/bpmn"
                     targetNamespace="http://valtimo.nl/test">
          <process id="$processKey" name="$name" isExecutable="true"
                   ${versionTag?.let { "operaton:versionTag=\"$it\"" } ?: ""} operaton:historyTimeToLive="1">
            <startEvent id="start" />
          </process>
        </definitions>
    """.trimIndent()

    private fun deleteAndAssertContentGone(id: BuildingBlockDefinitionId) {
        assertContent(id, present = true)

        mockMvc.delete("/api/management/v1/building-block/{key}/version/{versionTag}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }
        entityManager.flush()
        entityManager.clear()

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
        assertContent(id, present = false)
    }

    private fun assertContent(id: BuildingBlockDefinitionId, present: Boolean) {
        val versionTag = OPERATON_BUILDING_BLOCK_DEFINITION_VERSION_TAG_PREFIX + id
        val expectedCount = if (present) 1L else 0L

        assertThat(repositoryService.createProcessDefinitionQuery().versionTag(versionTag).count())
            .isEqualTo(expectedCount)
        assertThat(processDefinitionBuildingBlockDefinitionRepository.findAllByIdBuildingBlockDefinitionId(id))
            .hasSize(expectedCount.toInt())
        assertThat(repositoryService.createDecisionDefinitionQuery().versionTag(versionTag).count())
            .isEqualTo(expectedCount)
        assertThat(formDefinitionRepository.findAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag))
            .hasSize(expectedCount.toInt())
        assertThat(formFlowDefinitionRepository.findAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag))
            .hasSize(expectedCount.toInt())
        assertThat(jsonSchemaDocumentDefinitionRepository.existsById(JsonSchemaDocumentDefinitionId.forBuildingBlock(id.key, id)))
            .isEqualTo(present)
    }

    private fun createDefinitionWithContent(): BuildingBlockDefinitionId {
        val key = "deletion-${UUID.randomUUID().toString().take(8)}"
        val id = BuildingBlockDefinitionId.of(key, "1.0.0")

        runWithoutAuthorization {
            buildingBlockManagementService.create(
                CreateBuildingBlockDefinitionDto(key, id.versionTag.toString(), "Deletion block", null)
            )
            buildingBlockDecisionService.deployDecisionDefinition(id, "$key.dmn", dmn("$key-decision").byteInputStream())
            buildingBlockFormDefinitionService.createFormDefinition(id, "$key-form", "{}")
        }
        formFlowDefinitionRepository.save(FormFlowDefinition(FormFlowDefinitionId.existingId("$key-flow", id), "start", emptySet()))

        entityManager.flush()
        entityManager.clear()
        return id
    }

    private fun dmn(decisionKey: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <definitions xmlns="https://www.omg.org/spec/DMN/20191111/MODEL/" id="definitions_$decisionKey" name="DRD" namespace="http://camunda.org/schema/1.0/dmn">
          <decision id="$decisionKey" name="Decision">
            <decisionTable id="decisionTable_1">
              <input id="input_1">
                <inputExpression id="inputExpression_1" typeRef="string"><text>input</text></inputExpression>
              </input>
              <output id="output_1" name="result" typeRef="string" />
            </decisionTable>
          </decision>
        </definitions>
    """.trimIndent()
}
