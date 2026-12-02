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

package com.ritense.formflow.migration

import com.fasterxml.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.case_.service.migration.MigrationPlanApplier
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.formflow.AbstractFormFlowLinkTaskProvider.Companion.DOCUMENT_ID
import com.ritense.formflow.AbstractFormFlowLinkTaskProvider.Companion.PROCESS_INSTANCE_BUSINESS_KEY
import com.ritense.formflow.AbstractFormFlowLinkTaskProvider.Companion.PROCESS_INSTANCE_ID
import com.ritense.formflow.AbstractFormFlowLinkTaskProvider.Companion.TASK_INSTANCE_ID
import com.ritense.formflow.BaseIntegrationTest
import com.ritense.formflow.domain.definition.FormFlowDefinition
import com.ritense.formflow.domain.definition.FormFlowDefinitionId
import com.ritense.formflow.domain.definition.FormFlowStepId
import com.ritense.formflow.domain.instance.FormFlowInstance
import com.ritense.formflow.repository.FormFlowDefinitionRepository
import com.ritense.formflow.repository.FormFlowInstanceRepository
import com.ritense.formflow.service.FormFlowService
import com.ritense.formflow.web.rest.dto.FormFlowProcessLinkCreateRequestDto
import com.ritense.processdocument.domain.impl.request.NewDocumentAndStartProcessRequest
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.valtimo.contract.blueprint.migration.BlueprintMigrationId
import com.ritense.valtimo.contract.blueprint.migration.MigrationWarnings
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.json.JSONObject
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.TaskService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Transactional
internal class FormFlowInstanceMigrationComponentExecutorIntTest @Autowired constructor(
    private val migrationPlanApplier: MigrationPlanApplier,
    private val processDocumentService: ProcessDocumentService,
    private val processLinkService: ProcessLinkService,
    private val formFlowService: FormFlowService,
    private val formFlowDefinitionRepository: FormFlowDefinitionRepository,
    private val formFlowInstanceRepository: FormFlowInstanceRepository,
    private val repositoryService: RepositoryService,
    private val taskService: TaskService,
    private val objectMapper: ObjectMapper,
    private val entityManager: EntityManager,
    private val jdbcTemplate: JdbcTemplate,
) : BaseIntegrationTest() {

    @BeforeEach
    fun clearWarnings() {
        MigrationWarnings.clear()
    }

    @Test
    fun `migrating a case moves the form flow of its open task to the target version`() {
        val (documentId, taskId) = startCaseWithFormFlowTask()
        val sourceInstance = sourceInstance(documentId, taskId, startStep = targetDefinition().startStep)
        sourceInstance.complete(sourceInstance.currentFormFlowStepInstanceId!!, JSONObject(WOONPLAATS_SUBMISSION))
        formFlowInstanceRepository.saveAndFlush(sourceInstance)

        migrate(documentId)

        assertThat(formFlowInstanceRows()).containsExactly(FORM_FLOW_KEY to "000001.000000.000000")
        val step = formFlowInstanceRepository.findById(sourceInstance.id).orElseThrow().getCurrentStep()
        assertThat(step.stepKey).isEqualTo(targetDefinition().startStep)
        assertThat(step.submissionData).isNull()
        assertThat(JSONObject(step.temporarySubmissionData).similar(JSONObject(WOONPLAATS_SUBMISSION))).isTrue()
        assertThat(MigrationWarnings.drain()).isNull()
    }

    @Test
    fun `migrating a case deletes the form flow of its open task when its steps do not fit, with a warning`() {
        val (documentId, taskId) = startCaseWithFormFlowTask()
        formFlowInstanceRepository.saveAndFlush(sourceInstance(documentId, taskId, startStep = "woonplaats-oud"))

        migrate(documentId)

        assertThat(formFlowInstanceRows()).isEmpty()
        assertThat(MigrationWarnings.drain()).contains("was reset", taskId)
    }

    @Test
    fun `migrating a case leaves the form flow of a completed task alone`() {
        val (documentId, taskId) = startCaseWithFormFlowTask()
        formFlowInstanceRepository.saveAndFlush(sourceInstance(documentId, taskId, startStep = "woonplaats-oud"))
        runWithoutAuthorization { taskService.complete(taskId) }

        migrate(documentId)

        assertThat(formFlowInstanceRows()).containsExactly(FORM_FLOW_KEY to "000000.000001.000000-migrated")
        assertThat(MigrationWarnings.drain()).isNull()
    }

    @Test
    fun `migrating a case points a moved form flow at the process and document its task runs under now`() {
        val (documentId, taskId) = startCaseWithFormFlowTask()
        val sourceInstance = sourceInstance(documentId, taskId, startStep = targetDefinition().startStep)
        sourceInstance.updateAdditionalProperties(mapOf(PROCESS_INSTANCE_ID to "before-migration"))
        formFlowInstanceRepository.saveAndFlush(sourceInstance)
        val processInstanceId = taskService.createTaskQuery().taskId(taskId).singleResult().processInstanceId
        val newOwnerId = startCase().first
        // As AddBuildingBlockMigrationComponentExecutor hands a process to a building block
        jdbcTemplate.update(
            "UPDATE ACT_RU_EXECUTION SET BUSINESS_KEY_ = ? WHERE ID_ = ?", newOwnerId.toString(), processInstanceId
        )

        migrate(documentId)

        val properties = formFlowInstanceRepository.findById(sourceInstance.id).orElseThrow().getAdditionalProperties()
        assertThat(properties).containsEntry(DOCUMENT_ID, newOwnerId.toString())
            .containsEntry(PROCESS_INSTANCE_ID, processInstanceId)
            .containsEntry(PROCESS_INSTANCE_BUSINESS_KEY, newOwnerId.toString())
            .containsEntry(TASK_INSTANCE_ID, taskId)
    }

    private fun startCaseWithFormFlowTask(): Pair<UUID, String> {
        val processDefinition = repositoryService.createProcessDefinitionQuery()
            .latestVersion()
            .processDefinitionKey(PROCESS_DEFINITION_KEY)
            .singleResult()
        processLinkService.createProcessLink(
            FormFlowProcessLinkCreateRequestDto(
                processDefinitionId = processDefinition.id,
                activityId = "do-something",
                activityType = ActivityTypeWithEventName.USER_TASK_START,
                formFlowDefinitionKey = FORM_FLOW_KEY,
            ),
            PROFILE,
        )
        return startCase()
    }

    /** Document id and task id of a new profile case. */
    private fun startCase(): Pair<UUID, String> {
        val result = runWithoutAuthorization {
            processDocumentService.newDocumentAndStartProcess(
                NewDocumentAndStartProcessRequest(
                    PROCESS_DEFINITION_KEY,
                    NewDocumentRequest("profile", PROFILE.key, "1.0.0", objectMapper.readTree("{}"))
                )
            )
        }
        val documentId = result.resultingDocument().orElseThrow().id().id
        val processInstanceId = result.resultingProcessInstanceId().orElseThrow().toString()
        val task = taskService.createTaskQuery().processInstanceId(processInstanceId).singleResult()
        return documentId to task.id
    }

    /** The task's instance as a case migrated before this fix left it: on a copy of the form flow under the source version. */
    private fun sourceInstance(documentId: UUID, taskId: String, startStep: String): FormFlowInstance {
        val target = targetDefinition()
        val steps = target.steps.map { step ->
            val stepKey = if (step.id.key == target.startStep) startStep else step.id.key
            step.copy(id = FormFlowStepId.create(stepKey))
        }
        val sourceDefinition = formFlowDefinitionRepository.saveAndFlush(
            FormFlowDefinition(FormFlowDefinitionId.newId(FORM_FLOW_KEY, SOURCE_VERSION), startStep, steps.toSet())
        )
        return sourceDefinition.createInstance(
            mapOf(TASK_INSTANCE_ID to taskId, DOCUMENT_ID to documentId.toString())
        )
    }

    private fun migrate(documentId: UUID) {
        migrationPlanApplier.apply(BlueprintMigrationId.from(SOURCE_VERSION, "naar-1-0-0"), PROFILE, documentId)
        entityManager.flush()
        entityManager.clear()
    }

    private fun formFlowInstanceRows(): List<Pair<String, String>> {
        return jdbcTemplate.query("SELECT form_flow_definition_key, blueprint_version_tag FROM form_flow_instance") { rs, _ ->
            rs.getString("form_flow_definition_key") to rs.getString("blueprint_version_tag")
        }
    }

    private fun targetDefinition(): FormFlowDefinition = formFlowService.findDefinition(FORM_FLOW_KEY, PROFILE)

    companion object {
        private const val PROCESS_DEFINITION_KEY = "formflow-one-task-process"
        private const val FORM_FLOW_KEY = "inkomens_loket_alternate"
        private const val WOONPLAATS_SUBMISSION = """{"woonplaats":{"inUtrecht":true}}"""
        private val PROFILE = CaseDefinitionId("profile", "1.0.0")
        private val SOURCE_VERSION = CaseDefinitionId("profile", "0.1.0-migrated")
    }
}
