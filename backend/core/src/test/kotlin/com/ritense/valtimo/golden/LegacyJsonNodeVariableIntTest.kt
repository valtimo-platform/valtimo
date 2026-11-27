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

package com.ritense.valtimo.golden

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.ritense.valtimo.BaseIntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.ProcessEngineConfiguration
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl
import org.operaton.bpm.engine.variable.Variables
import org.operaton.bpm.engine.variable.value.ObjectValue
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.nio.file.Files
import java.nio.file.Paths

/**
 * BesluitenApiPlugin and ExactPlugin store JsonNode results as Java-serialized process variables. The fixture holds
 * variables written by the Boot 3.5 baseline, so installations upgrading from 13.x keep reading them.
 */
@Transactional
class LegacyJsonNodeVariableIntTest : BaseIntegrationTest() {

    @Autowired
    lateinit var repositoryService: RepositoryService

    @Autowired
    lateinit var processEngineConfiguration: ProcessEngineConfiguration

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @BeforeEach
    fun deployProcess() {
        if (repositoryService.createProcessDefinitionQuery().processDefinitionKey(PROCESS_KEY).count() == 0L) {
            repositoryService.createDeployment().addString("$PROCESS_KEY.bpmn", PROCESS).deploy()
        }
    }

    @Test
    fun `JSON node variables written by the baseline read back`() {
        if (System.getenv("VALTIMO_GOLDEN_UPDATE") == "true") {
            record()
        }
        val fixture = objectMapper.readTree(Files.readString(FIXTURE))
        assertThat(fixture.size()).isEqualTo(CASES.size)

        withJavaSerialization {
            fixture.forEach { variable ->
                val name = variable.get("name").textValue()
                val processInstanceId = runtimeService.startProcessInstanceByKey(
                    PROCESS_KEY,
                    mapOf(
                        name to Variables.serializedObjectValue(variable.get("valueSerialized").textValue())
                            .serializationDataFormat(variable.get("serializationDataFormat").textValue())
                            .objectTypeName(variable.get("objectTypeName").textValue())
                            .create()
                    )
                ).id

                val value = runtimeService.getVariable(processInstanceId, name)

                assertThat(value).describedAs(name).isEqualTo(objectMapper.readTree(variable.get("json").textValue()))
            }
        }
    }

    private fun record() {
        val fixture = JsonNodeFactory.instance.arrayNode()
        CASES.forEach { (name, json) ->
            val processInstanceId = runtimeService.startProcessInstanceByKey(
                PROCESS_KEY,
                mapOf(name to objectMapper.readTree(json))
            ).id
            val stored = checkNotNull(runtimeService.getVariableTyped<ObjectValue>(processInstanceId, name, false))
            fixture.addObject()
                .put("name", name)
                .put("json", json)
                .put("objectTypeName", stored.objectTypeName)
                .put("serializationDataFormat", stored.serializationDataFormat)
                .put("valueSerialized", stored.valueSerialized)
        }
        Files.createDirectories(FIXTURE.parent)
        Files.writeString(FIXTURE, objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(fixture) + "\n")
    }

    private fun withJavaSerialization(block: () -> Unit) {
        val configuration = processEngineConfiguration as ProcessEngineConfigurationImpl
        val enabled = configuration.isJavaSerializationFormatEnabled
        configuration.isJavaSerializationFormatEnabled = true
        try {
            block()
        } finally {
            configuration.isJavaSerializationFormatEnabled = enabled
        }
    }

    companion object {
        private val FIXTURE = Paths.get("src", "test", "resources", "golden", "LegacyJsonNodeVariableIntTest", "variables.json")
        private const val PROCESS_KEY = "legacy-json-node-variable-process"

        private val CASES = listOf(
            "besluit" to """{"url":"https://example.com/besluiten/api/v1/besluiten/1","identificatie":"B-1","verantwoordelijkeOrganisatie":"002220647","besluittype":"https://example.com/catalogi/api/v1/besluittypen/1","zaak":null,"datum":"2024-01-02","toelichting":"Toelichting met é en €","ingangsdatum":"2024-01-02","vervaldatum":null,"vervalreden":"","publicatiedatum":null,"verzenddatum":null,"uiterlijkeReactiedatum":null}""",
            "exactList" to """[{"ID":"0b5b2f3a-1c4d-4e5f-8a9b-0c1d2e3f4a5b","Amount":12.50,"Quantity":3,"Active":true,"Lines":[{"Code":"A"},{"Code":"B"}],"Note":null}]""",
            "exactObject" to """{"d":{"results":[{"Code":"X","Value":1.0E-3}],"__next":"https://start.exactonline.nl/api/v1/1/next"}}""",
        )

        private val PROCESS = """
            <?xml version="1.0" encoding="UTF-8"?>
            <bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL" id="legacy" targetNamespace="http://bpmn.io/schema/bpmn">
              <bpmn:process id="$PROCESS_KEY" name="Legacy JSON node variable process" isExecutable="true">
                <bpmn:startEvent id="start" />
                <bpmn:sequenceFlow id="to-task" sourceRef="start" targetRef="wait" />
                <bpmn:userTask id="wait" name="Wait" />
                <bpmn:sequenceFlow id="to-end" sourceRef="wait" targetRef="end" />
                <bpmn:endEvent id="end" />
              </bpmn:process>
            </bpmn:definitions>
        """.trimIndent()
    }
}
