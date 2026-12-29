/*
 *  Copyright 2015-2024 Ritense BV, the Netherlands.
 *
 *  Licensed under EUPL, Version 1.2 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *  https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" basis,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */

package com.ritense.processdocument.sse.domain.listener

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.document.domain.Document
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.document.service.DocumentService
import com.ritense.processdocument.domain.impl.OperatonProcessInstanceId
import com.ritense.processdocument.service.ProcessDocumentAssociationService
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.processdocument.sse.event.TaskUpdateSseEvent
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.document.CaseDocumentResolver
import com.ritense.valtimo.contract.event.TaskTeamAssignedEvent
import com.ritense.valtimo.operaton.repository.OperatonHistoricProcessInstanceSpecificationHelper
import com.ritense.valtimo.operaton.service.OperatonHistoryService
import com.ritense.valtimo.security.exceptions.TaskNotFoundException
import com.ritense.valtimo.service.OperatonProcessService
import com.ritense.valtimo.service.OperatonTaskService
import com.ritense.valtimo.web.sse.service.SseSubscriptionService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.operaton.bpm.spring.boot.starter.event.TaskEvent
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener
import java.util.UUID

@Component
@SkipComponentScan
class TaskUpdateListener(
    private val sseSubscriptionService: SseSubscriptionService,
    private val processDocumentService: ProcessDocumentService,
    private val caseDocumentResolver: CaseDocumentResolver,
    private val documentService: DocumentService,
    private val operatonTaskService: OperatonTaskService,
    private val operatonProcessService: OperatonProcessService,
    private val operatonHistoryService: OperatonHistoryService,
    private val processDocumentAssociationService: ProcessDocumentAssociationService,
) {

    @TransactionalEventListener(
        condition = "#taskEvent.eventName=='create' " +
            "|| #taskEvent.eventName=='assignment' " +
            "|| #taskEvent.eventName=='complete' " +
            "|| #taskEvent.eventName=='delete'",
        fallbackExecution = true
    )
    fun handle(taskEvent: TaskEvent) {
        resolveAndNotify(taskEvent.id, taskEvent.processInstanceId) {
            processDocumentService.getDocument(OperatonProcessInstanceId(taskEvent.processInstanceId), null)
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    fun handleTeamAssignment(event: TaskTeamAssignedEvent): Unit = runWithoutAuthorization {
        val task = try {
            operatonTaskService.findTaskById(event.taskId)
        } catch (e: TaskNotFoundException) {
            logger.debug(e) { "Task ${event.taskId} no longer exists, skipping the task update notification" }
            return@runWithoutAuthorization
        }
        resolveAndNotify(event.taskId, task.getProcessInstanceId()) {
            processDocumentService.getDocument(OperatonProcessInstanceId(task.getProcessInstanceId()), task)
        }
    }

    // Both listeners run after commit, so the process instance may have ended in the very transaction that fired the event.
    private fun resolveAndNotify(taskId: String, processInstanceId: String, resolveDocument: () -> Document) {
        val document = try {
            resolveDocument()
        } catch (e: Exception) {
            if (processInstanceExists(processInstanceId)) throw e
            val endedDocument = findEndedProcessDocument(processInstanceId)
            if (endedDocument == null) {
                logger.debug(e) { "Process instance $processInstanceId has ended, skipping the task update notification for task $taskId" }
                return
            }
            endedDocument
        }
        notifyTaskUpdate(taskId, document)
    }

    // Ended instances only live in history; fall back to the association when the business key is no document id.
    private fun findEndedProcessDocument(processInstanceId: String): Document? = runWithoutAuthorization {
        val businessKeyId = operatonHistoryService
            .findHistoricProcessInstance(OperatonHistoricProcessInstanceSpecificationHelper.byId(processInstanceId))
            ?.businessKey
            ?.let { runCatching { UUID.fromString(it) }.getOrNull() }
        val documentId = businessKeyId
            ?: processDocumentAssociationService.findProcessDocumentInstance(OperatonProcessInstanceId(processInstanceId))
                .orElse(null)
                ?.processDocumentInstanceId()
                ?.documentId()
                ?.id
        documentId?.let { documentService.findBy(JsonSchemaDocumentId.existingId(it)).orElse(null) }
    }

    private fun processInstanceExists(processInstanceId: String) =
        runWithoutAuthorization { operatonProcessService.findProcessInstanceById(processInstanceId).isPresent }

    private fun notifyTaskUpdate(taskId: String, document: Document) {
        try {
            val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(document.id().id)
            val caseDocument = if (caseDocumentId == document.id().id) {
                document
            } else {
                documentService[caseDocumentId.toString()]
            }
            sseSubscriptionService.notifySubscribers(
                TaskUpdateSseEvent(
                    taskId = taskId,
                    documentId = caseDocument.id().toString(),
                    caseDefinitionKey = caseDocument.definitionId().name(),
                )
            )
        } catch (e: Exception) {
            logger.error(e) { "Failed to send SSE notification for task update on task $taskId" }
        }
    }

    companion object {
        private val logger = KotlinLogging.logger {}
    }
}