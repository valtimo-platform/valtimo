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

package com.ritense.buildingblock.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.buildingblock.BaseIntegrationTest
import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.repository.BuildingBlockInstanceRepository
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.document.domain.impl.event.JsonSchemaDocumentCreatedEvent
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.processdocument.domain.impl.request.NewDocumentAndStartProcessRequest
import com.ritense.processdocument.service.ProcessDocumentAuditService
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.repository.ProcessLinkRepository
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.event.TaskCompletedEvent
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.TaskService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageRequest
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Transactional
class BuildingBlockCaseAuditLogIT @Autowired constructor(
    private val processDocumentAuditService: ProcessDocumentAuditService,
    private val processDocumentService: ProcessDocumentService,
    private val processLinkRepository: ProcessLinkRepository,
    private val buildingBlockInstanceRepository: BuildingBlockInstanceRepository,
    private val repositoryService: RepositoryService,
    private val taskService: TaskService,
    private val objectMapper: ObjectMapper,
) : BaseIntegrationTest() {

    @Test
    fun `case audit log lists the completed user task of a building block`() {
        val caseDocumentId = startCaseWithBuildingBlockTask()
        val task = taskService.createTaskQuery().taskDefinitionKey(USER_TASK_ID).singleResult()

        runWithoutAuthorization { taskService.complete(task.id) }

        val auditEvents = caseAuditLog(caseDocumentId)
        assertThat(auditEvents.filterIsInstance<TaskCompletedEvent>().map { it.taskName })
            .containsExactly(USER_TASK_NAME)
    }

    @Test
    fun `case audit log leaves out the document events of a building block`() {
        val caseDocumentId = startCaseWithBuildingBlockTask()
        assertThat(buildingBlockInstanceRepository.findAllByCaseDocumentId(caseDocumentId)).hasSize(1)

        val createdDocumentIds = caseAuditLog(caseDocumentId)
            .filterIsInstance<JsonSchemaDocumentCreatedEvent>()
            .map { it.documentId }
        assertThat(createdDocumentIds).containsExactly(caseDocumentId)
    }

    private fun caseAuditLog(caseDocumentId: UUID) = runWithoutAuthorization {
        processDocumentAuditService.getAuditLog(
            JsonSchemaDocumentId.existingId(caseDocumentId),
            PageRequest.of(0, 50)
        )
    }.content.map { it.auditEvent }

    private fun startCaseWithBuildingBlockTask(): UUID {
        processLinkRepository.save(
            BuildingBlockProcessLink(
                id = UUID.randomUUID(),
                processDefinitionId = processDefinitionId(MAIN_PROCESS_KEY),
                activityId = CALL_ACTIVITY_ID,
                activityType = ActivityTypeWithEventName.CALL_ACTIVITY_START,
                buildingBlockDefinitionId = BuildingBlockDefinitionId.of(BUILDING_BLOCK_KEY, BUILDING_BLOCK_VERSION),
                pluginConfigurationMappings = emptyMap(),
                inputMappings = emptyList()
            )
        )

        return runWithoutAuthorization {
            processDocumentService.newDocumentAndStartProcess(
                NewDocumentAndStartProcessRequest(
                    MAIN_PROCESS_KEY,
                    NewDocumentRequest(
                        CASE_DEFINITION_KEY,
                        CASE_DEFINITION_KEY,
                        CASE_DEFINITION_VERSION,
                        objectMapper.createObjectNode()
                    )
                )
            )
        }.resultingDocument().orElseThrow().id().id
    }

    private fun processDefinitionId(processKey: String): String {
        return repositoryService.createProcessDefinitionQuery()
            .processDefinitionKey(processKey)
            .latestVersion()
            .singleResult()
            .id
    }

    companion object {
        private const val BUILDING_BLOCK_KEY = "bezwaar"
        private const val BUILDING_BLOCK_VERSION = "1.0.0"
        private const val CASE_DEFINITION_KEY = "bb-case"
        private const val CASE_DEFINITION_VERSION = "1.0.0"
        private const val MAIN_PROCESS_KEY = "bb-call-activity-main-with-user-task"
        private const val CALL_ACTIVITY_ID = "callActivity"
        private const val USER_TASK_ID = "bbUserTask"
        private const val USER_TASK_NAME = "BB User Task"
    }
}
