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

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.document.service.DocumentService
import com.ritense.formflow.AbstractFormFlowLinkTaskProvider.Companion.DOCUMENT_ID
import com.ritense.formflow.AbstractFormFlowLinkTaskProvider.Companion.PROCESS_INSTANCE_BUSINESS_KEY
import com.ritense.formflow.AbstractFormFlowLinkTaskProvider.Companion.PROCESS_INSTANCE_ID
import com.ritense.formflow.AbstractFormFlowLinkTaskProvider.Companion.TASK_INSTANCE_ID
import com.ritense.formflow.FormFlowInstanceVersionAligner
import com.ritense.formflow.FormFlowInstanceVersionAligner.Outcome
import com.ritense.formflow.FormFlowProcessLinkDefinitionResolver
import com.ritense.formflow.domain.FormFlowProcessLink
import com.ritense.formflow.domain.instance.FormFlowInstance
import com.ritense.formflow.service.FormFlowService
import com.ritense.processdocument.service.ProcessDefinitionCaseDefinitionService
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.blueprint.migration.BlueprintMigrationId
import com.ritense.valtimo.contract.blueprint.migration.MigrationComponentExecutor
import com.ritense.valtimo.contract.blueprint.migration.MigrationWarnings
import com.ritense.valtimo.operaton.service.OperatonRepositoryService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.operaton.bpm.engine.RuntimeService
import org.operaton.bpm.engine.TaskService
import org.operaton.bpm.engine.runtime.ProcessInstance
import org.operaton.bpm.engine.task.Task
import org.springframework.core.annotation.Order
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Puts the form flow instances of a migrated instance's open tasks on the form flows of its new version. Order 600 — after processes (200) and building blocks (250–500) are on their new versions. */
@Order(600)
@Transactional
class FormFlowInstanceMigrationComponentExecutor(
    private val formFlowService: FormFlowService,
    private val processLinkService: ProcessLinkService,
    private val taskService: TaskService,
    private val runtimeService: RuntimeService,
    private val documentService: DocumentService,
    repositoryService: OperatonRepositoryService,
    processDefinitionCaseDefinitionService: ProcessDefinitionCaseDefinitionService,
) : MigrationComponentExecutor {

    private val instanceAligner = FormFlowInstanceVersionAligner(
        formFlowService,
        FormFlowProcessLinkDefinitionResolver(
            formFlowService, repositoryService, processDefinitionCaseDefinitionService, documentService
        ),
    )

    override fun componentKey() = COMPONENT_KEY

    override fun execute(migrationId: BlueprintMigrationId, target: BlueprintId, ownerDocumentId: UUID) {
        formFlowService.findInstances(mapOf(DOCUMENT_ID to ownerDocumentId.toString()))
            .forEach { align(it, ownerDocumentId) }
    }

    private fun align(instance: FormFlowInstance, documentId: UUID) {
        val taskId = instance.getAdditionalProperties()[TASK_INSTANCE_ID]?.toString() ?: return
        // Completed task: its instance is history.
        val task = taskService.createTaskQuery().taskId(taskId).singleResult() ?: return
        val processLink = processLinkService.getProcessLinks(task.processDefinitionId, task.taskDefinitionKey)
            .filterIsInstance<FormFlowProcessLink>()
            .firstOrNull()
            ?: return

        val taskName = task.name ?: task.taskDefinitionKey
        when (val outcome = instanceAligner.align(instance, processLink, documentId) { taskProperties(task) }) {
            is Outcome.Deleted -> warn(
                "The form flow of task '$taskName' ('$taskId') under '$documentId' was reset: its steps on " +
                    "'${outcome.source}' do not fit '${outcome.target}'. The data entered so far is lost; the " +
                    "form flow starts empty when the task is opened."
            )
            is Outcome.Unresolved -> warn(
                "The form flow of task '$taskName' ('$taskId') under '$documentId' was left on " +
                    "'${instance.formFlowDefinition.id.blueprintId}': " +
                    (outcome.reason ?: "the form flow its process link names could not be found")
            )
            Outcome.Kept, Outcome.Moved -> Unit
        }
    }

    /**
     * The task context a new instance would get, read from the engine: migration may have changed the task's process
     * or business key in this transaction.
     */
    private fun taskProperties(task: Task): Map<String, Any?> {
        val processInstance = findProcessInstance(task.processInstanceId)
        return mapOf(
            PROCESS_INSTANCE_ID to task.processInstanceId,
            PROCESS_INSTANCE_BUSINESS_KEY to processInstance?.businessKey,
            DOCUMENT_ID to processInstance?.let { findDocumentId(it) }?.toString(),
        )
    }

    /** The business key of the nearest process instance up the call chain that has one, as an existing document id. */
    private fun findDocumentId(processInstance: ProcessInstance): UUID? {
        var current: ProcessInstance = processInstance
        while (current.businessKey == null) {
            current = runtimeService.createProcessInstanceQuery().subProcessInstanceId(current.id).singleResult()
                ?: return null
        }
        val documentId = runCatching { UUID.fromString(current.businessKey) }.getOrNull() ?: return null
        val exists = runWithoutAuthorization {
            documentService.findBy(JsonSchemaDocumentId.existingId(documentId)).isPresent
        }
        return documentId.takeIf { exists }
    }

    private fun findProcessInstance(processInstanceId: String): ProcessInstance? =
        runtimeService.createProcessInstanceQuery().processInstanceId(processInstanceId).singleResult()

    private fun warn(message: String) {
        logger.warn { message }
        MigrationWarnings.warn(message)
    }

    companion object {
        const val COMPONENT_KEY = "formFlowInstanceAlignment"
        private val logger = KotlinLogging.logger {}
    }
}
