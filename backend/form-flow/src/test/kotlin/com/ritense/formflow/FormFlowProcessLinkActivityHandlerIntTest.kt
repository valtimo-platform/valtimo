/*
 * Copyright 2015-2024 Ritense BV, the Netherlands.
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

package com.ritense.formflow

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.form.domain.FormDisplayType
import com.ritense.form.domain.FormSizes
import com.ritense.formflow.AbstractFormFlowLinkTaskProvider.Companion.TASK_INSTANCE_ID
import com.ritense.formflow.domain.definition.FormFlowDefinition
import com.ritense.formflow.domain.definition.FormFlowDefinitionId
import com.ritense.formflow.domain.definition.FormFlowStepId
import com.ritense.formflow.repository.FormFlowDefinitionRepository
import com.ritense.formflow.repository.FormFlowInstanceRepository
import com.ritense.formflow.service.FormFlowService
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.domain.ProcessLink
import com.ritense.processlink.service.ProcessLinkActivityService
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.valtimo.operaton.domain.OperatonTask
import com.ritense.valtimo.operaton.repository.OperatonTaskSpecificationHelper.Companion.byProcessInstanceId
import com.ritense.valtimo.contract.authentication.AuthoritiesConstants.USER
import com.ritense.formflow.domain.FormFlowProcessLink
import com.ritense.formflow.web.rest.dto.FormFlowProcessLinkCreateRequestDto
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.service.OperatonProcessService
import com.ritense.valtimo.service.OperatonTaskService
import com.ritense.formflow.service.FormFlowRegistryService
import jakarta.persistence.EntityManager
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.operaton.bpm.engine.RepositoryService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.json.JSONObject
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.transaction.annotation.Transactional

@Transactional
internal class FormFlowProcessLinkActivityHandlerIntTest: BaseIntegrationTest() {

    @Autowired
    lateinit var formFlowInstanceRepository: FormFlowInstanceRepository

    @Autowired
    lateinit var processLinkService: ProcessLinkService

    @Autowired
    lateinit var processLinkActivityService: ProcessLinkActivityService

    @Autowired
    lateinit var operatonProcessService: OperatonProcessService

    @Autowired
    lateinit var taskService: OperatonTaskService

    @Autowired
    lateinit var repositoryService: RepositoryService

    @Autowired
    lateinit var processLinkActivityHandler :FormFlowProcessLinkActivityHandler

    @Autowired
    lateinit var formFlowService: FormFlowService

    @Autowired
    lateinit var formFlowRegistryService: FormFlowRegistryService

    @Autowired
    lateinit var formFlowDefinitionRepository: FormFlowDefinitionRepository

    @Autowired
    lateinit var entityManager: EntityManager

    @Test
    fun `should not create form flow instance when Operaton user task is created`() {
        val caseDefinitionId = CaseDefinitionId("profile", "1.0.0")
        val processDefinition = repositoryService.createProcessDefinitionQuery()
            .latestVersion()
            .processDefinitionKey("formflow-one-task-process")
            .singleResult()

        processLinkService.createProcessLink(
            FormFlowProcessLinkCreateRequestDto(
                processDefinitionId = processDefinition.id,
                activityId = "do-something",
                activityType = ActivityTypeWithEventName.USER_TASK_START,
                formFlowDefinitionKey = "inkomens_loket_alternate"
            ),
            caseDefinitionId
        )

        runWithoutAuthorization{
            operatonProcessService.startProcess(
                processDefinition.key,
                UUID.randomUUID().toString(),
                caseDefinitionId,
                mapOf()
            )
        }

        assertEquals(0, formFlowInstanceRepository.findAll().size)
    }

    @Test
    @WithMockUser(username = TEST_USER, authorities = [USER])
    fun `should create form flow instance when task is opened`() {
        val caseDefinitionId = CaseDefinitionId("profile", "1.0.0")
        val processDefinition = repositoryService.createProcessDefinitionQuery()
            .latestVersion()
            .processDefinitionKey("formflow-one-task-process")
            .singleResult()

        processLinkService.createProcessLink(
            FormFlowProcessLinkCreateRequestDto(
                processDefinitionId = processDefinition.id,
                activityId = "do-something",
                activityType = ActivityTypeWithEventName.USER_TASK_START,
                formFlowDefinitionKey = "inkomens_loket_alternate"
            ),
            caseDefinitionId
        )

        val processInstance = runWithoutAuthorization {
            operatonProcessService.startProcess(
                processDefinition.key,
                UUID.randomUUID().toString(),
                caseDefinitionId,
                mapOf()
            )
        }

        val task = taskService.findTask(byProcessInstanceId(processInstance.processInstanceDto.id))

        assertEquals(0, formFlowInstanceRepository.findAll().size)

        processLinkActivityService.openTask(UUID.fromString(task.id))

        assertEquals(1, formFlowInstanceRepository.findAll().size)
    }

    @Test
    fun `should retrieve form-flow and create instance`(){
        val processLinkId = UUID.randomUUID()

        val processDefinition = repositoryService.createProcessDefinitionQuery()
            .latestVersion()
            .processDefinitionKey("formflow-one-task-process")
            .singleResult()

        val formFlowDefinition = formFlowService.findDefinition("inkomens_loket_alternate", CaseDefinitionId("profile", "1.0.0"))

        val processLink: ProcessLink = FormFlowProcessLink(
            id = processLinkId,
            processDefinitionId = processDefinition.id,
            activityId = "some_activity_id",
            activityType = ActivityTypeWithEventName.START_EVENT_START,
            formFlowDefinitionKey = formFlowDefinition?.id?.key!!,
            formDisplayType = FormDisplayType.modal,
            formSize = FormSizes.large,
            subtitles = listOf("subtitle-1"))

        val result = processLinkActivityHandler.getStartEventObject(
            processDefinition.id,
            null,
            "some-document",
            processLink
        )
        val dbFormFlowInstances = formFlowInstanceRepository.findAll().filter { it.formFlowDefinition.id.toString() == "inkomens_loket_alternate" }
        assertEquals(1, dbFormFlowInstances.size)
        assertEquals("form-flow",result.type)
        assertEquals(dbFormFlowInstances[0].id.id,result.properties.formFlowInstanceId)
        assertEquals(FormDisplayType.modal, result.properties.formDisplayType)
        assertEquals(FormSizes.large, result.properties.formSize)
        assertEquals(listOf("subtitle-1"), result.properties.subtitles)
        val additionalProperties = dbFormFlowInstances[0].getAdditionalProperties()
        assertEquals(additionalProperties["documentDefinitionName"], "some-document")
        assertEquals(additionalProperties["processDefinitionKey"], "formflow-one-task-process")
        assertEquals(additionalProperties["processDefinitionId"], processDefinition.id)
    }

    @Test
    @WithMockUser(username = TEST_USER, authorities = [USER])
    fun `should only put registry-declared additional properties on task-opened instances`() {
        val caseDefinitionId = CaseDefinitionId("profile", "1.0.0")
        val processDefinition = repositoryService.createProcessDefinitionQuery()
            .latestVersion()
            .processDefinitionKey("formflow-one-task-process")
            .singleResult()

        processLinkService.createProcessLink(
            FormFlowProcessLinkCreateRequestDto(
                processDefinitionId = processDefinition.id,
                activityId = "do-something",
                activityType = ActivityTypeWithEventName.USER_TASK_START,
                formFlowDefinitionKey = "inkomens_loket_alternate"
            ),
            caseDefinitionId
        )
        val processInstance = runWithoutAuthorization {
            operatonProcessService.startProcess(
                processDefinition.key,
                UUID.randomUUID().toString(),
                caseDefinitionId,
                mapOf()
            )
        }
        val task = taskService.findTask(byProcessInstanceId(processInstance.processInstanceDto.id))

        processLinkActivityService.openTask(UUID.fromString(task.id))

        // Guards against drift between what the handler populates and what the registry documents
        // for the editor.
        val declaredUserTaskProperties = formFlowRegistryService.getRegistry()
            .additionalProperties
            .filter { it.context == "userTask" }
            .map { it.name }
        val instanceProperties = formFlowInstanceRepository.findAll().single().getAdditionalProperties().keys

        assertThat(instanceProperties).isNotEmpty
        assertThat(declaredUserTaskProperties).containsAll(instanceProperties)
    }

    @Test
    fun `should only put registry-declared additional properties on start-event instances`() {
        val processDefinition = repositoryService.createProcessDefinitionQuery()
            .latestVersion()
            .processDefinitionKey("formflow-one-task-process")
            .singleResult()
        val formFlowDefinition = formFlowService.findDefinition(
            "inkomens_loket_alternate",
            CaseDefinitionId("profile", "1.0.0")
        )
        val processLink: ProcessLink = FormFlowProcessLink(
            id = UUID.randomUUID(),
            processDefinitionId = processDefinition.id,
            activityId = "some_activity_id",
            activityType = ActivityTypeWithEventName.START_EVENT_START,
            formFlowDefinitionKey = formFlowDefinition?.id?.key!!,
            formDisplayType = FormDisplayType.modal,
            formSize = FormSizes.large,
            subtitles = listOf()
        )

        processLinkActivityHandler.getStartEventObject(
            processDefinition.id,
            null,
            "some-document",
            processLink
        )

        // Guards against drift between what the handler populates and what the registry documents
        // for the editor.
        val declaredStartEventProperties = formFlowRegistryService.getRegistry()
            .additionalProperties
            .filter { it.context == "startEvent" }
            .map { it.name }
        val instanceProperties = formFlowInstanceRepository.findAll()
            .single { it.formFlowDefinition.id.toString() == "inkomens_loket_alternate" }
            .getAdditionalProperties()
            .keys

        assertThat(instanceProperties).isNotEmpty
        assertThat(declaredStartEventProperties).containsAll(instanceProperties)
    }

    @Test
    @WithMockUser(username = TEST_USER, authorities = [USER])
    fun `should move the form flow instance of a migrated task to the first step of the target version`() {
        val task = startTaskLinkedTo("inkomens_loket_alternate")
        val targetDefinition = formFlowService.findDefinition("inkomens_loket_alternate", PROFILE)
        val sourceDefinition = saveCopy(targetDefinition, SOURCE_VERSION)
        val sourceInstance = sourceDefinition.createInstance(mapOf(TASK_INSTANCE_ID to task.id))
        sourceInstance.complete(
            sourceInstance.currentFormFlowStepInstanceId!!,
            JSONObject("""{"woonplaats":{"inUtrecht":true}}""")
        )
        formFlowInstanceRepository.saveAndFlush(sourceInstance)

        val result = processLinkActivityService.openTask(UUID.fromString(task.id))

        entityManager.flush()
        entityManager.clear()
        val instance = formFlowInstanceRepository.findAll().single()
        assertEquals(sourceInstance.id.id, (result.properties as FormFlowTaskOpenResultProperties).formFlowInstanceId)
        assertEquals(targetDefinition.id.blueprintId, instance.formFlowDefinition.id.blueprintId)
        val firstStep = instance.getCurrentStep()
        assertEquals("woonplaats", firstStep.stepKey)
        assertEquals(null, firstStep.submissionData)
        assertEquals("""{"woonplaats":{"inUtrecht":true}}""", JSONObject(firstStep.temporarySubmissionData).toString())
    }

    @Test
    @WithMockUser(username = TEST_USER, authorities = [USER])
    fun `should replace the form flow instance of a migrated task when a visited step is gone in the target version`() {
        val task = startTaskLinkedTo("inkomens_loket_alternate")
        val targetDefinition = formFlowService.findDefinition("inkomens_loket_alternate", PROFILE)
        val sourceDefinition = saveCopy(targetDefinition, SOURCE_VERSION, startStep = "woonplaats-oud")
        val sourceInstance = formFlowInstanceRepository.saveAndFlush(
            sourceDefinition.createInstance(mapOf(TASK_INSTANCE_ID to task.id))
        )

        val result = processLinkActivityService.openTask(UUID.fromString(task.id))

        entityManager.flush()
        entityManager.clear()
        val instance = formFlowInstanceRepository.findAll().single()
        assertThat(formFlowInstanceRepository.findById(sourceInstance.id)).isEmpty
        assertEquals(instance.id.id, (result.properties as FormFlowTaskOpenResultProperties).formFlowInstanceId)
        assertEquals(targetDefinition.id.blueprintId, instance.formFlowDefinition.id.blueprintId)
        assertEquals("woonplaats", instance.getCurrentStep().stepKey)
    }

    @Test
    @WithMockUser(username = TEST_USER, authorities = [USER])
    fun `should keep the form flow instance when the task links to another form flow of the same version`() {
        // 12 -> 13 upgrade: instances stay on 'key-<their version>', links on ':latest' point at the newest one
        val task = startTaskLinkedTo("inkomens_loket_alternate")
        val linkedDefinition = formFlowService.findDefinition("inkomens_loket_alternate", PROFILE)
        val ownDefinition = saveCopy(linkedDefinition, PROFILE, key = "inkomens_loket_alternate-1")
        val ownInstance = formFlowInstanceRepository.saveAndFlush(
            ownDefinition.createInstance(mapOf(TASK_INSTANCE_ID to task.id))
        )

        val result = processLinkActivityService.openTask(UUID.fromString(task.id))

        entityManager.flush()
        entityManager.clear()
        val instance = formFlowInstanceRepository.findAll().single()
        assertEquals(ownInstance.id.id, (result.properties as FormFlowTaskOpenResultProperties).formFlowInstanceId)
        assertEquals("inkomens_loket_alternate-1", instance.formFlowDefinition.id.key)
    }

    private fun startTaskLinkedTo(formFlowDefinitionKey: String): OperatonTask {
        val processDefinition = repositoryService.createProcessDefinitionQuery()
            .latestVersion()
            .processDefinitionKey("formflow-one-task-process")
            .singleResult()
        processLinkService.createProcessLink(
            FormFlowProcessLinkCreateRequestDto(
                processDefinitionId = processDefinition.id,
                activityId = "do-something",
                activityType = ActivityTypeWithEventName.USER_TASK_START,
                formFlowDefinitionKey = formFlowDefinitionKey
            ),
            PROFILE
        )
        val processInstance = runWithoutAuthorization {
            operatonProcessService.startProcess(processDefinition.key, UUID.randomUUID().toString(), PROFILE, mapOf())
        }
        return taskService.findTask(byProcessInstanceId(processInstance.processInstanceDto.id))
    }

    /** Copy of [definition] under [caseDefinitionId], optionally renamed or with its start step renamed. */
    private fun saveCopy(
        definition: FormFlowDefinition,
        caseDefinitionId: CaseDefinitionId,
        key: String = definition.id.key,
        startStep: String = definition.startStep,
    ): FormFlowDefinition {
        val steps = definition.steps.map { step ->
            val stepKey = if (step.id.key == definition.startStep) startStep else step.id.key
            step.copy(id = FormFlowStepId.create(stepKey))
        }
        return formFlowDefinitionRepository.saveAndFlush(
            FormFlowDefinition(
                id = FormFlowDefinitionId.newId(key, caseDefinitionId),
                startStep = startStep,
                steps = steps.toSet(),
            )
        )
    }

    companion object {
        private const val TEST_USER = "user@valtimo.nl"
        private val PROFILE = CaseDefinitionId("profile", "1.0.0")
        private val SOURCE_VERSION = CaseDefinitionId("profile", "0.1.0-migrated")
    }
}
