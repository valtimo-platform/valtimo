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

package com.ritense.valtimo.decision

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.exporter.request.ProcessDefinitionExportRequest
import com.ritense.valtimo.BaseIntegrationTest
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.exporter.ProcessDefinitionExporter
import com.ritense.valtimo.service.OperatonProcessService
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.model.bpmn.instance.CallActivity
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

@Transactional
class GlobalProcessBindingIntTest @Autowired constructor(
    private val operatonProcessService: OperatonProcessService,
    private val repositoryService: RepositoryService,
    private val processDefinitionExporter: ProcessDefinitionExporter,
) : BaseIntegrationTest() {

    @Test
    fun `deploy leaves an expression called element unpinned in building block and case definition processes`() {
        listOf(BUILDING_BLOCK_ID, CASE_DEFINITION_ID).forEach { blueprintId ->
            val callActivity = repositoryService.getBpmnModelInstance(deployCaller(blueprintId, PROCESS_KEY_EXPRESSION))
                .getModelElementsByType(CallActivity::class.java).single()

            assertThat(callActivity.calledElement).isEqualTo(PROCESS_KEY_EXPRESSION)
            assertThat(callActivity.operatonCalledElementBinding).isNull()
            assertThat(callActivity.operatonCalledElementVersionTag).isNull()
        }
    }

    @Test
    fun `an expression called element calls the latest global process with that key`() {
        deployGlobalProcess("v1")
        val callerIds = listOf(BUILDING_BLOCK_ID, CASE_DEFINITION_ID).map { deployCaller(it, PROCESS_KEY_EXPRESSION) }
        val versionTwo = deployGlobalProcess("v2")

        callerIds.forEach {
            val subProcess = startAndGetSubProcess(it, mapOf("processKey" to GLOBAL_PROCESS_KEY))

            assertThat(subProcess.processDefinitionId).isEqualTo(versionTwo)
            assertThat(subProcess.businessKey).isEqualTo(BUSINESS_KEY)
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["1.0", VERSION_TAG_EXPRESSION])
    fun `building block deploy rejects a called element by global version tag`(versionTag: String) {
        assertThatThrownBy { deployCaller(BUILDING_BLOCK_ID, GLOBAL_PROCESS_KEY, versionTag) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Use an expression as the key instead")
    }

    @Test
    fun `case definition export skips an expression called element`() {
        val callerId = deployCaller(CASE_DEFINITION_ID, PROCESS_KEY_EXPRESSION)

        assertThat(export(callerId).relatedRequests).isEmpty()
    }

    @Test
    fun `case definition export skips a called element by global version tag`() {
        val callerId = deployCaller(CASE_DEFINITION_ID, GLOBAL_PROCESS_KEY, "1.0")

        assertThat(export(callerId).relatedRequests).isEmpty()
    }

    private fun startAndGetSubProcess(callerId: String, variables: Map<String, Any>) =
        runtimeService.createProcessInstanceQuery()
            .superProcessInstanceId(runtimeService.startProcessInstanceById(callerId, BUSINESS_KEY, variables).id)
            .singleResult()!!

    private fun export(callerId: String) = runWithoutAuthorization {
        processDefinitionExporter.export(ProcessDefinitionExportRequest(callerId, CASE_DEFINITION_ID))
    }

    private fun deployGlobalProcess(taskName: String): String =
        runWithoutAuthorization {
            operatonProcessService.deploy(null, "$GLOBAL_PROCESS_KEY.bpmn", globalBpmn(taskName).byteInputStream())
        }.deployedProcessDefinitions.single().id

    private fun deployCaller(blueprintId: BlueprintId, calledElement: String, calledVersionTag: String? = null): String =
        runWithoutAuthorization {
            operatonProcessService.deploy(
                blueprintId,
                "$CALLER_KEY.bpmn",
                callerBpmn(calledElement, calledVersionTag).byteInputStream()
            )
        }.deployedProcessDefinitions.single().id

    private fun globalBpmn(taskName: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL" id="definitions" targetNamespace="http://bpmn.io/schema/bpmn">
          <bpmn:process id="$GLOBAL_PROCESS_KEY" isExecutable="true">
            <bpmn:startEvent id="start" />
            <bpmn:sequenceFlow id="toTask" sourceRef="start" targetRef="task" />
            <bpmn:userTask id="task" name="$taskName" />
            <bpmn:sequenceFlow id="toEnd" sourceRef="task" targetRef="end" />
            <bpmn:endEvent id="end" />
          </bpmn:process>
        </bpmn:definitions>
    """.trimIndent()

    private fun callerBpmn(calledElement: String, calledVersionTag: String?) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:camunda="http://camunda.org/schema/1.0/bpmn" id="definitions" targetNamespace="http://bpmn.io/schema/bpmn">
          <bpmn:process id="$CALLER_KEY" isExecutable="true">
            <bpmn:startEvent id="start" />
            <bpmn:sequenceFlow id="toCall" sourceRef="start" targetRef="call" />
            <bpmn:callActivity id="call" calledElement="$calledElement"${calledVersionTag?.let { " camunda:calledElementBinding=\"versionTag\" camunda:calledElementVersionTag=\"$it\"" } ?: ""}>
              <bpmn:extensionElements>
                <camunda:in businessKey="#{execution.processBusinessKey}" />
              </bpmn:extensionElements>
            </bpmn:callActivity>
            <bpmn:sequenceFlow id="toEnd" sourceRef="call" targetRef="end" />
            <bpmn:endEvent id="end" />
          </bpmn:process>
        </bpmn:definitions>
    """.trimIndent()

    private companion object {
        const val GLOBAL_PROCESS_KEY = "global-process-binding-test"
        const val CALLER_KEY = "global-process-binding-test-caller"
        const val BUSINESS_KEY = "global-process-binding-test-business-key"
        const val PROCESS_KEY_EXPRESSION = "\${processKey}"
        const val VERSION_TAG_EXPRESSION = "\${globalVersionTag}"
        val BUILDING_BLOCK_ID = BuildingBlockDefinitionId.of("global-process-bb", "1.0.0")
        val CASE_DEFINITION_ID = CaseDefinitionId.of("global-process-case", "1.0.0")
    }
}
