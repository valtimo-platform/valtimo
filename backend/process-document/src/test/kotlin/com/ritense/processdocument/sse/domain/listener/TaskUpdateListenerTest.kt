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

package com.ritense.processdocument.sse.domain.listener

import com.ritense.document.domain.Document
import com.ritense.document.domain.DocumentDefinition
import com.ritense.document.service.DocumentService
import com.ritense.processdocument.domain.ProcessDocumentInstance
import com.ritense.processdocument.domain.ProcessDocumentInstanceId
import com.ritense.processdocument.service.ProcessDocumentAssociationService
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.processdocument.sse.event.TaskUpdateSseEvent
import com.ritense.valtimo.contract.document.CaseDocumentResolver
import com.ritense.valtimo.contract.event.TaskTeamAssignedEvent
import com.ritense.valtimo.operaton.domain.OperatonHistoricProcessInstance
import com.ritense.valtimo.operaton.domain.OperatonTask
import com.ritense.valtimo.operaton.service.OperatonHistoryService
import com.ritense.valtimo.security.exceptions.TaskNotFoundException
import com.ritense.valtimo.service.OperatonProcessService
import com.ritense.valtimo.service.OperatonTaskService
import com.ritense.valtimo.web.sse.service.SseSubscriptionService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.operaton.bpm.engine.runtime.ProcessInstance
import org.operaton.bpm.spring.boot.starter.event.TaskEvent
import java.util.Optional
import java.util.UUID
import kotlin.test.assertEquals

class TaskUpdateListenerTest {

    lateinit var sseSubscriptionService: SseSubscriptionService
    lateinit var processDocumentService: ProcessDocumentService
    lateinit var caseDocumentResolver: CaseDocumentResolver
    lateinit var documentService: DocumentService
    lateinit var operatonTaskService: OperatonTaskService
    lateinit var operatonProcessService: OperatonProcessService
    lateinit var operatonHistoryService: OperatonHistoryService
    lateinit var processDocumentAssociationService: ProcessDocumentAssociationService
    lateinit var taskUpdateListener: TaskUpdateListener

    @BeforeEach
    fun setUp() {
        sseSubscriptionService = mock()
        processDocumentService = mock()
        caseDocumentResolver = mock()
        documentService = mock()
        operatonTaskService = mock()
        operatonProcessService = mock()
        operatonHistoryService = mock()
        processDocumentAssociationService = mock()
        taskUpdateListener = TaskUpdateListener(
            sseSubscriptionService,
            processDocumentService,
            caseDocumentResolver,
            documentService,
            operatonTaskService,
            operatonProcessService,
            operatonHistoryService,
            processDocumentAssociationService,
        )
    }

    @Test
    fun `should send SSE event with case document id for case task`() {
        val caseDocumentId = UUID.randomUUID()
        val taskId = UUID.randomUUID().toString()
        val processInstanceId = UUID.randomUUID().toString()
        val caseDefinitionKey = "house"

        val taskEvent = mock<TaskEvent>()
        whenever(taskEvent.id).thenReturn(taskId)
        whenever(taskEvent.processInstanceId).thenReturn(processInstanceId)

        val document = mockDocument(caseDocumentId, caseDefinitionKey)
        whenever(processDocumentService.getDocument(any(), anyOrNull())).thenReturn(document)
        whenever(caseDocumentResolver.resolveCaseDocumentId(caseDocumentId)).thenReturn(caseDocumentId)

        taskUpdateListener.handle(taskEvent)

        val eventCaptor = argumentCaptor<TaskUpdateSseEvent>()
        verify(sseSubscriptionService).notifySubscribers(eventCaptor.capture())

        val event = eventCaptor.firstValue
        assertEquals(taskId, event.taskId)
        assertEquals(caseDocumentId.toString(), event.documentId)
        assertEquals(caseDefinitionKey, event.caseDefinitionKey)
    }

    @Test
    fun `should send SSE event with case document id for building block task`() {
        val bbDocumentId = UUID.randomUUID()
        val caseDocumentId = UUID.randomUUID()
        val taskId = UUID.randomUUID().toString()
        val processInstanceId = UUID.randomUUID().toString()
        val bbDefinitionKey = "bezwaar"
        val caseDefinitionKey = "house"

        val taskEvent = mock<TaskEvent>()
        whenever(taskEvent.id).thenReturn(taskId)
        whenever(taskEvent.processInstanceId).thenReturn(processInstanceId)

        val bbDocument = mockDocument(bbDocumentId, bbDefinitionKey)
        val caseDocument = mockDocument(caseDocumentId, caseDefinitionKey)
        whenever(processDocumentService.getDocument(any(), anyOrNull())).thenReturn(bbDocument)
        whenever(caseDocumentResolver.resolveCaseDocumentId(bbDocumentId)).thenReturn(caseDocumentId)
        whenever(documentService[caseDocumentId.toString()]).thenReturn(caseDocument)

        taskUpdateListener.handle(taskEvent)

        val eventCaptor = argumentCaptor<TaskUpdateSseEvent>()
        verify(sseSubscriptionService).notifySubscribers(eventCaptor.capture())

        val event = eventCaptor.firstValue
        assertEquals(taskId, event.taskId)
        assertEquals(caseDocumentId.toString(), event.documentId)
        assertEquals(caseDefinitionKey, event.caseDefinitionKey)
    }

    @Test
    fun `should send SSE event when team is assigned to task`() {
        val caseDocumentId = UUID.randomUUID()
        val taskId = UUID.randomUUID().toString()
        val processInstanceId = UUID.randomUUID().toString()
        val caseDefinitionKey = "house"

        val task = mock<OperatonTask>()
        whenever(task.getProcessInstanceId()).thenReturn(processInstanceId)
        whenever(operatonTaskService.findTaskById(taskId)).thenReturn(task)

        val document = mockDocument(caseDocumentId, caseDefinitionKey)
        whenever(processDocumentService.getDocument(any(), anyOrNull())).thenReturn(document)
        whenever(caseDocumentResolver.resolveCaseDocumentId(caseDocumentId)).thenReturn(caseDocumentId)

        val event = TaskTeamAssignedEvent(taskId, null, null, "INTAKE_TEAM", "Intake Team")
        taskUpdateListener.handleTeamAssignment(event)

        val eventCaptor = argumentCaptor<TaskUpdateSseEvent>()
        verify(sseSubscriptionService).notifySubscribers(eventCaptor.capture())

        val sseEvent = eventCaptor.firstValue
        assertEquals(taskId, sseEvent.taskId)
        assertEquals(caseDocumentId.toString(), sseEvent.documentId)
        assertEquals(caseDefinitionKey, sseEvent.caseDefinitionKey)
    }

    @Test
    fun `should send SSE event when team is unassigned from task`() {
        val caseDocumentId = UUID.randomUUID()
        val taskId = UUID.randomUUID().toString()
        val processInstanceId = UUID.randomUUID().toString()
        val caseDefinitionKey = "house"

        val task = mock<OperatonTask>()
        whenever(task.getProcessInstanceId()).thenReturn(processInstanceId)
        whenever(operatonTaskService.findTaskById(taskId)).thenReturn(task)

        val document = mockDocument(caseDocumentId, caseDefinitionKey)
        whenever(processDocumentService.getDocument(any(), anyOrNull())).thenReturn(document)
        whenever(caseDocumentResolver.resolveCaseDocumentId(caseDocumentId)).thenReturn(caseDocumentId)

        val event = TaskTeamAssignedEvent(taskId, "INTAKE_TEAM", "Intake Team", null, null)
        taskUpdateListener.handleTeamAssignment(event)

        val eventCaptor = argumentCaptor<TaskUpdateSseEvent>()
        verify(sseSubscriptionService).notifySubscribers(eventCaptor.capture())

        val sseEvent = eventCaptor.firstValue
        assertEquals(taskId, sseEvent.taskId)
        assertEquals(caseDocumentId.toString(), sseEvent.documentId)
        assertEquals(caseDefinitionKey, sseEvent.caseDefinitionKey)
    }

    @Test
    fun `should send SSE event with case document id when completing the task ends the process instance`() {
        val documentId = UUID.randomUUID()
        val taskId = UUID.randomUUID().toString()
        val processInstanceId = UUID.randomUUID().toString()
        val caseDefinitionKey = "house"

        val taskEvent = mock<TaskEvent>()
        whenever(taskEvent.id).thenReturn(taskId)
        whenever(taskEvent.processInstanceId).thenReturn(processInstanceId)

        whenever(processDocumentService.getDocument(any(), anyOrNull()))
            .thenThrow(RuntimeException("Process instance not found by id $processInstanceId"))
        whenever(operatonProcessService.findProcessInstanceById(processInstanceId)).thenReturn(Optional.empty())
        val historicInstance = mock<OperatonHistoricProcessInstance>()
        whenever(historicInstance.businessKey).thenReturn(documentId.toString())
        whenever(operatonHistoryService.findHistoricProcessInstance(any())).thenReturn(historicInstance)
        val document = mockDocument(documentId, caseDefinitionKey)
        whenever(documentService.findBy(any())).thenReturn(Optional.of(document))
        whenever(caseDocumentResolver.resolveCaseDocumentId(documentId)).thenReturn(documentId)

        taskUpdateListener.handle(taskEvent)

        val eventCaptor = argumentCaptor<TaskUpdateSseEvent>()
        verify(sseSubscriptionService).notifySubscribers(eventCaptor.capture())
        val event = eventCaptor.firstValue
        assertEquals(taskId, event.taskId)
        assertEquals(documentId.toString(), event.documentId)
        assertEquals(caseDefinitionKey, event.caseDefinitionKey)
    }

    @Test
    fun `should send SSE event using the process document association when the ended process has no document business key`() {
        val documentId = UUID.randomUUID()
        val taskId = UUID.randomUUID().toString()
        val processInstanceId = UUID.randomUUID().toString()
        val caseDefinitionKey = "house"

        val taskEvent = mock<TaskEvent>()
        whenever(taskEvent.id).thenReturn(taskId)
        whenever(taskEvent.processInstanceId).thenReturn(processInstanceId)

        whenever(processDocumentService.getDocument(any(), anyOrNull()))
            .thenThrow(RuntimeException("Process instance not found by id $processInstanceId"))
        whenever(operatonProcessService.findProcessInstanceById(processInstanceId)).thenReturn(Optional.empty())
        val historicInstance = mock<OperatonHistoricProcessInstance>()
        whenever(historicInstance.businessKey).thenReturn("not-a-uuid")
        whenever(operatonHistoryService.findHistoricProcessInstance(any())).thenReturn(historicInstance)

        val document = mockDocument(documentId, caseDefinitionKey)
        val processDocumentInstanceId = mock<ProcessDocumentInstanceId>()
        val documentIdentifier = document.id()
        whenever(processDocumentInstanceId.documentId()).thenReturn(documentIdentifier)
        val processDocumentInstance = mock<ProcessDocumentInstance>()
        whenever(processDocumentInstance.processDocumentInstanceId()).thenReturn(processDocumentInstanceId)
        doReturn(Optional.of(processDocumentInstance)).whenever(processDocumentAssociationService)
            .findProcessDocumentInstance(any())
        whenever(documentService.findBy(any())).thenReturn(Optional.of(document))
        whenever(caseDocumentResolver.resolveCaseDocumentId(documentId)).thenReturn(documentId)

        taskUpdateListener.handle(taskEvent)

        val eventCaptor = argumentCaptor<TaskUpdateSseEvent>()
        verify(sseSubscriptionService).notifySubscribers(eventCaptor.capture())
        val event = eventCaptor.firstValue
        assertEquals(taskId, event.taskId)
        assertEquals(documentId.toString(), event.documentId)
        assertEquals(caseDefinitionKey, event.caseDefinitionKey)
    }

    @Test
    fun `should not notify when the process instance has ended and no document can be resolved`() {
        val taskId = UUID.randomUUID().toString()
        val processInstanceId = UUID.randomUUID().toString()

        val taskEvent = mock<TaskEvent>()
        whenever(taskEvent.id).thenReturn(taskId)
        whenever(taskEvent.processInstanceId).thenReturn(processInstanceId)

        whenever(processDocumentService.getDocument(any(), anyOrNull()))
            .thenThrow(RuntimeException("Process instance not found by id $processInstanceId"))
        whenever(operatonProcessService.findProcessInstanceById(processInstanceId)).thenReturn(Optional.empty())
        whenever(operatonHistoryService.findHistoricProcessInstance(any())).thenReturn(null)
        doReturn(Optional.empty<ProcessDocumentInstance>()).whenever(processDocumentAssociationService)
            .findProcessDocumentInstance(any())

        taskUpdateListener.handle(taskEvent)

        verify(sseSubscriptionService, never()).notifySubscribers(any())
    }

    @Test
    fun `should rethrow when the document cannot be resolved for a running process instance`() {
        val taskId = UUID.randomUUID().toString()
        val processInstanceId = UUID.randomUUID().toString()

        val taskEvent = mock<TaskEvent>()
        whenever(taskEvent.id).thenReturn(taskId)
        whenever(taskEvent.processInstanceId).thenReturn(processInstanceId)

        whenever(processDocumentService.getDocument(any(), anyOrNull())).thenThrow(RuntimeException("Something broke"))
        whenever(operatonProcessService.findProcessInstanceById(processInstanceId))
            .thenReturn(Optional.of(mock<ProcessInstance>()))

        assertThrows<RuntimeException> { taskUpdateListener.handle(taskEvent) }

        verify(sseSubscriptionService, never()).notifySubscribers(any())
    }

    @Test
    fun `should not notify when the team assigned task can no longer be found`() {
        val taskId = UUID.randomUUID().toString()

        whenever(operatonTaskService.findTaskById(taskId)).thenThrow(TaskNotFoundException(taskId))

        taskUpdateListener.handleTeamAssignment(TaskTeamAssignedEvent(taskId, null, null, "INTAKE_TEAM", "Intake Team"))

        verify(sseSubscriptionService, never()).notifySubscribers(any())
    }

    private fun mockDocument(documentId: UUID, definitionName: String): Document {
        val docId = mock<Document.Id>()
        whenever(docId.id).thenReturn(documentId)
        whenever(docId.toString()).thenReturn(documentId.toString())

        val definitionId = mock<DocumentDefinition.Id>()
        whenever(definitionId.name()).thenReturn(definitionName)

        val document = mock<Document>()
        whenever(document.id()).thenReturn(docId)
        whenever(document.definitionId()).thenReturn(definitionId)
        return document
    }
}