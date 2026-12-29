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
import org.operaton.bpm.model.bpmn.instance.BusinessRuleTask
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

@Transactional
class GlobalDecisionBindingIntTest @Autowired constructor(
    private val operatonProcessService: OperatonProcessService,
    private val repositoryService: RepositoryService,
    private val processDefinitionExporter: ProcessDefinitionExporter,
) : BaseIntegrationTest() {

    @Test
    fun `deploy leaves an expression decision key unpinned in building block and case definition processes`() {
        listOf(BUILDING_BLOCK_ID, CASE_DEFINITION_ID).forEach { blueprintId ->
            val task = repositoryService.getBpmnModelInstance(deployBpmn(blueprintId, DECISION_KEY_EXPRESSION))
                .getModelElementsByType(BusinessRuleTask::class.java).single()

            assertThat(task.operatonDecisionRef).isEqualTo(DECISION_KEY_EXPRESSION)
            assertThat(task.operatonDecisionRefBinding).isNull()
            assertThat(task.operatonDecisionRefVersionTag).isNull()
        }
    }

    @Test
    fun `an expression decision key calls the latest global decision with that key`() {
        deployDmn("global-1")
        val processDefinitionIds = listOf(BUILDING_BLOCK_ID, CASE_DEFINITION_ID)
            .map { deployBpmn(it, DECISION_KEY_EXPRESSION) }
        deployDmn("global-2")

        processDefinitionIds.forEach {
            assertThat(evaluate(it, mapOf("decisionKey" to DECISION_KEY))).isEqualTo("global-2")
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["1.0", VERSION_TAG_EXPRESSION])
    fun `building block deploy rejects a decision reference by global version tag`(versionTag: String) {
        assertThatThrownBy { deployBpmn(BUILDING_BLOCK_ID, DECISION_KEY, versionTag) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("Use an expression as the key instead")
    }

    @Test
    fun `case definition export skips an expression decision key`() {
        val processDefinitionId = deployBpmn(CASE_DEFINITION_ID, DECISION_KEY_EXPRESSION)

        assertThat(export(processDefinitionId).relatedRequests).isEmpty()
    }

    @Test
    fun `case definition export skips a decision reference by global version tag`() {
        val processDefinitionId = deployBpmn(CASE_DEFINITION_ID, DECISION_KEY, "1.0")

        assertThat(export(processDefinitionId).relatedRequests).isEmpty()
    }

    private fun evaluate(processDefinitionId: String, variables: Map<String, Any> = emptyMap()): Any? {
        val processInstance = runtimeService.startProcessInstanceById(processDefinitionId, variables)
        return runtimeService.getVariable(processInstance.id, "result")
    }

    private fun export(processDefinitionId: String) = runWithoutAuthorization {
        processDefinitionExporter.export(ProcessDefinitionExportRequest(processDefinitionId, CASE_DEFINITION_ID))
    }

    private fun deployDmn(output: String) =
        runWithoutAuthorization {
            operatonProcessService.deploy(null, "$DECISION_KEY.dmn", dmn(output).byteInputStream())
        }

    private fun deployBpmn(blueprintId: BlueprintId, decisionRef: String, decisionVersionTag: String? = null): String =
        runWithoutAuthorization {
            operatonProcessService.deploy(
                blueprintId,
                "$PROCESS_KEY.bpmn",
                bpmn(decisionRef, decisionVersionTag).byteInputStream()
            )
        }.deployedProcessDefinitions.single().id

    private fun dmn(output: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <definitions xmlns="https://www.omg.org/spec/DMN/20191111/MODEL/" id="definitions" name="definitions" namespace="http://camunda.org/schema/1.0/dmn">
          <decision id="$DECISION_KEY" name="Global decision test">
            <decisionTable id="decisionTable" hitPolicy="FIRST">
              <input id="input" label="Any">
                <inputExpression id="inputExpression" typeRef="string"><text>"any"</text></inputExpression>
              </input>
              <output id="output" name="source" typeRef="string" />
              <rule id="rule">
                <inputEntry id="inputEntry"><text>-</text></inputEntry>
                <outputEntry id="outputEntry"><text>"$output"</text></outputEntry>
              </rule>
            </decisionTable>
          </decision>
        </definitions>
    """.trimIndent()

    private fun bpmn(decisionRef: String, decisionVersionTag: String?) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:camunda="http://camunda.org/schema/1.0/bpmn" id="definitions" targetNamespace="http://bpmn.io/schema/bpmn">
          <bpmn:process id="$PROCESS_KEY" isExecutable="true">
            <bpmn:startEvent id="start" />
            <bpmn:sequenceFlow id="toDecision" sourceRef="start" targetRef="decision" />
            <bpmn:businessRuleTask id="decision" camunda:decisionRef="$decisionRef"${decisionVersionTag?.let { " camunda:decisionRefBinding=\"versionTag\" camunda:decisionRefVersionTag=\"$it\"" } ?: ""} camunda:resultVariable="result" camunda:mapDecisionResult="singleEntry" />
            <bpmn:sequenceFlow id="toWait" sourceRef="decision" targetRef="wait" />
            <bpmn:userTask id="wait" />
            <bpmn:sequenceFlow id="toEnd" sourceRef="wait" targetRef="end" />
            <bpmn:endEvent id="end" />
          </bpmn:process>
        </bpmn:definitions>
    """.trimIndent()

    private companion object {
        const val DECISION_KEY = "global-decision-binding-test"
        const val PROCESS_KEY = "global-decision-binding-test-process"
        const val DECISION_KEY_EXPRESSION = "\${decisionKey}"
        const val VERSION_TAG_EXPRESSION = "\${globalVersionTag}"
        val BUILDING_BLOCK_ID = BuildingBlockDefinitionId.of("global-decision-bb", "1.0.0")
        val CASE_DEFINITION_ID = CaseDefinitionId.of("global-decision-case", "1.0.0")
    }
}
