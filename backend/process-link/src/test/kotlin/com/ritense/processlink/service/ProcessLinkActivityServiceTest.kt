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

package com.ritense.processlink.service

import com.ritense.authorization.AuthorizationService
import com.ritense.document.service.DocumentService
import com.ritense.processlink.domain.ProcessLink
import com.ritense.processlink.web.rest.dto.ProcessLinkActivityResult
import com.ritense.valtimo.operaton.domain.OperatonTask
import com.ritense.valtimo.operaton.dto.OperatonTaskDto
import com.ritense.valtimo.operaton.service.OperatonRepositoryService
import com.ritense.valtimo.repository.operaton.dto.TaskInstanceWithIdentityLink
import com.ritense.valtimo.service.OperatonProcessService
import com.ritense.valtimo.service.OperatonTaskService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.operaton.bpm.engine.runtime.ProcessInstance
import org.springframework.security.access.AccessDeniedException
import java.util.Optional
import java.util.UUID


class ProcessLinkActivityServiceTest {

    @Mock
    lateinit var taskService: OperatonTaskService

    @Mock
    lateinit var processLinkService: ProcessLinkService

    @Mock
    lateinit var processLinkActivityHandler: ProcessLinkActivityHandler<Map<String, Any>>

    lateinit var processLinkActivityService: ProcessLinkActivityService

    @Mock
    lateinit var authorizationService: AuthorizationService

    @Mock
    lateinit var operatonRepositoryService: OperatonRepositoryService

    @Mock
    lateinit var documentService: DocumentService

    @Mock
    lateinit var operatonTaskService: OperatonTaskService

    @Mock
    lateinit var operatonProcessService: OperatonProcessService

    @BeforeEach
    fun init() {
        MockitoAnnotations.openMocks(this)
        processLinkActivityService = ProcessLinkActivityService(
            processLinkService,
            taskService,
            listOf(processLinkActivityHandler),
            authorizationService,
            operatonRepositoryService,
            documentService,
            operatonTaskService,
            operatonProcessService,
        )
    }

    @Test
    fun `should use task provider to open task`() {
        val taskId = UUID.randomUUID()
        val task: OperatonTask = mock()
        whenever(task.id).thenReturn(taskId.toString())
        whenever(task.getProcessDefinitionId()).thenReturn("some-process:1")
        whenever(task.taskDefinitionKey).thenReturn("some-activity")

        val processLink: ProcessLink = mock()
        val processLinkActivityResult = ProcessLinkActivityResult<Map<String, Any>>(UUID.randomUUID(), "test", null, null, mapOf())

        whenever(taskService.findTaskOrThrow(any())).thenReturn(task)
        whenever(processLinkService.getProcessLinks(any(), any())).thenReturn(listOf(processLink))
        whenever(processLinkActivityHandler.supports(processLink)).thenReturn(true)
        whenever(processLinkActivityHandler.openTask(task, processLink)).thenReturn(processLinkActivityResult)

        processLinkActivityService.openTask(taskId)

        verify(processLinkActivityHandler).supports(processLink)
        verify(processLinkActivityHandler).openTask(task, processLink)
    }

    @Test
    fun `lists every task of a process when one task's process link cannot be opened`() {
        val taskWithMissingForm = taskOfProcess()
        val otherTask = taskOfProcess()
        givenOpenTasks(taskWithMissingForm, otherTask)
        val processLink: ProcessLink = mock()
        val otherTaskResult = ProcessLinkActivityResult<Map<String, Any>>(UUID.randomUUID(), "form", null, null, mapOf())
        whenever(processLinkService.getProcessLinks(any(), any())).thenReturn(listOf(processLink))
        whenever(processLinkActivityHandler.supports(processLink)).thenReturn(true)
        whenever(processLinkActivityHandler.openTask(taskWithMissingForm.operatonTask, processLink))
            .thenThrow(RuntimeException("Form definition not found by id ${UUID.randomUUID()}"))
        whenever(processLinkActivityHandler.openTask(otherTask.operatonTask, processLink)).thenReturn(otherTaskResult)

        val result = processLinkActivityService.getTasksWithProcessLinks(PROCESS_INSTANCE_ID)

        assertThat(result.map { it.task }).containsExactly(taskWithMissingForm.taskInstance, otherTask.taskInstance)
        assertThat(result.map { it.processLinkActivityResult }).containsExactly(null, otherTaskResult)
    }

    @Test
    fun `fails the task list when opening a task's process link is not allowed`() {
        val task = taskOfProcess()
        givenOpenTasks(task)
        val processLink: ProcessLink = mock()
        whenever(processLinkService.getProcessLinks(any(), any())).thenReturn(listOf(processLink))
        whenever(processLinkActivityHandler.supports(processLink)).thenReturn(true)
        whenever(processLinkActivityHandler.openTask(task.operatonTask, processLink))
            .thenThrow(AccessDeniedException("Unauthorized"))

        assertThrows<AccessDeniedException> {
            processLinkActivityService.getTasksWithProcessLinks(PROCESS_INSTANCE_ID)
        }
    }

    private fun taskOfProcess(): TaskOfProcess {
        val taskId = UUID.randomUUID().toString()
        val operatonTask: OperatonTask = mock()
        whenever(operatonTask.id).thenReturn(taskId)
        whenever(operatonTask.getProcessDefinitionId()).thenReturn("some-process:1")
        whenever(operatonTask.taskDefinitionKey).thenReturn("user-task-$taskId")
        val taskDto: OperatonTaskDto = mock()
        whenever(taskDto.id).thenReturn(taskId)
        val taskInstance: TaskInstanceWithIdentityLink = mock()
        whenever(taskInstance.taskDto).thenReturn(taskDto)
        return TaskOfProcess(operatonTask, taskInstance)
    }

    private fun givenOpenTasks(vararg tasks: TaskOfProcess) {
        val processInstance: ProcessInstance = mock()
        whenever(processInstance.id).thenReturn(PROCESS_INSTANCE_ID)
        whenever(processInstance.businessKey).thenReturn("business-key")
        whenever(operatonProcessService.findProcessInstanceById(PROCESS_INSTANCE_ID)).thenReturn(Optional.of(processInstance))
        whenever(operatonTaskService.getProcessInstanceTasks(PROCESS_INSTANCE_ID, "business-key"))
            .thenReturn(tasks.map { it.taskInstance })
        val operatonTasks = tasks.map { it.operatonTask }
        whenever(taskService.findTaskOrThrow(any())).thenReturn(operatonTasks.first(), *operatonTasks.drop(1).toTypedArray())
    }

    private data class TaskOfProcess(
        val operatonTask: OperatonTask,
        val taskInstance: TaskInstanceWithIdentityLink,
    )

    companion object {
        private const val PROCESS_INSTANCE_ID = "process-instance-id"
    }
}
