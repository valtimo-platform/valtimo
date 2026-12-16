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

package com.ritense.valtimo.exporter

import com.ritense.exporter.request.ProcessDefinitionExportRequest
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.operaton.domain.OperatonProcessDefinition
import com.ritense.valtimo.operaton.service.OperatonRepositoryService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.operaton.bpm.engine.RepositoryService
import java.io.ByteArrayInputStream

@ExtendWith(MockitoExtension::class)
class ProcessDefinitionExporterTest {

    @Mock
    lateinit var operatonRepositoryService: OperatonRepositoryService

    @Mock
    lateinit var repositoryService: RepositoryService

    private lateinit var exporter: ProcessDefinitionExporter

    @BeforeEach
    fun before() {
        exporter = ProcessDefinitionExporter(operatonRepositoryService, repositoryService)
    }

    @Test
    fun `should export the process and skip a call activity with an expression called element`() {
        mockRootProcess(
            """calledElement="${'$'}{extraProcesKey}" camunda:calledElementBinding="versionTag" """ +
                """camunda:calledElementVersionTag="${'$'}{extraProcesVersionTag}""""
        )

        val result = exporter.export(ProcessDefinitionExportRequest(ROOT_ID, CASE_DEFINITION_ID))

        assertThat(result.exportFiles.single().path)
            .isEqualTo("config/case/option-a-test/1-0-0/bpmn/$ROOT_KEY.bpmn")
        assertThat(result.relatedRequests).isEmpty()
        verify(operatonRepositoryService, never()).findProcessDefinition(any())
    }

    @Test
    fun `should skip a call activity with an expression version tag`() {
        mockRootProcess(
            """calledElement="extra-proces-test" camunda:calledElementBinding="versionTag" """ +
                """camunda:calledElementVersionTag="#{extraProcesVersionTag}""""
        )

        val result = exporter.export(ProcessDefinitionExportRequest(ROOT_ID, CASE_DEFINITION_ID))

        assertThat(result.relatedRequests).isEmpty()
        verify(operatonRepositoryService, never()).findProcessDefinition(any())
    }

    private fun mockRootProcess(callActivityAttributes: String) {
        val processDefinition = mock<OperatonProcessDefinition>()
        whenever(processDefinition.id).thenReturn(ROOT_ID)
        whenever(processDefinition.key).thenReturn(ROOT_KEY)
        whenever(operatonRepositoryService.findProcessDefinitionById(ROOT_ID)).thenReturn(processDefinition)
        whenever(repositoryService.getProcessModel(ROOT_ID)).thenReturn(ByteArrayInputStream(bpmn(callActivityAttributes).toByteArray()))
    }

    private fun bpmn(callActivityAttributes: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL"
                          xmlns:camunda="http://camunda.org/schema/1.0/bpmn"
                          id="Definitions_1" targetNamespace="http://bpmn.io/schema/bpmn">
          <bpmn:process id="$ROOT_KEY" isExecutable="true">
            <bpmn:startEvent id="StartEvent_1" />
            <bpmn:callActivity id="CallActivity_1" $callActivityAttributes />
          </bpmn:process>
        </bpmn:definitions>
    """.trimIndent()

    private companion object {
        const val ROOT_ID = "root-id"
        const val ROOT_KEY = "option-a-direct"
        val CASE_DEFINITION_ID: CaseDefinitionId = CaseDefinitionId.of("option-a-test", "1.0.0")
    }
}
