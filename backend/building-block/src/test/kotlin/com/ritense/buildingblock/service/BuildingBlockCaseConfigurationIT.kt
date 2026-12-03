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
import com.ritense.buildingblock.domain.CaseDefinitionBuildingBlockLink
import com.ritense.buildingblock.domain.instance.BuildingBlockInstance
import com.ritense.buildingblock.processlink.domain.BuildingBlockInputMapping
import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.repository.BuildingBlockInstanceRepository
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.case_.caseconfiguration.service.CaseConfigurationService
import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.document.service.DocumentService
import com.ritense.processdocument.domain.impl.request.NewDocumentAndStartProcessRequest
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.repository.ProcessLinkRepository
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valueresolver.ValueResolverService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.RuntimeService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Transactional
class BuildingBlockCaseConfigurationIT @Autowired constructor(
    private val buildingBlockInstanceRepository: BuildingBlockInstanceRepository,
    private val caseDefinitionBuildingBlockLinkRepository: CaseDefinitionBuildingBlockLinkRepository,
    private val caseConfigurationService: CaseConfigurationService,
    private val documentService: DocumentService,
    private val objectMapper: ObjectMapper,
    private val processDocumentService: ProcessDocumentService,
    private val processLinkRepository: ProcessLinkRepository,
    private val repositoryService: RepositoryService,
    private val runtimeService: RuntimeService,
    private val valueResolverService: ValueResolverService,
) : BaseIntegrationTest() {

    @Test
    fun `should use the case default in a building block gateway when no environment value is set`() {
        linkBuildingBlockToCaseProcess()

        startCaseViaCallActivity()

        assertThat(activeBuildingBlockActivities()).containsExactly("socratesRegistered")
    }

    @Test
    fun `should use the case environment value in a building block gateway`() {
        linkBuildingBlockToCaseProcess()
        setEnvironmentValue("nee")

        startCaseViaCallActivity()

        assertThat(activeBuildingBlockActivities()).containsExactly("socratesSkipped")
    }

    @Test
    fun `should use the case environment value in a building block started as a case action`() {
        caseDefinitionBuildingBlockLinkRepository.save(
            CaseDefinitionBuildingBlockLink(
                caseDefinitionId = CASE_DEFINITION_ID,
                buildingBlockDefinitionId = BUILDING_BLOCK_DEFINITION_ID,
                inputMappings = emptyList(),
                outputMappings = emptyList(),
            )
        )
        setEnvironmentValue("nee")
        val caseDocumentId = createCaseDocument()

        runWithoutAuthorization {
            runtimeService.startProcessInstanceByKey(BUILDING_BLOCK_PROCESS_KEY, caseDocumentId.toString(), emptyMap())
        }

        assertThat(buildingBlockInstance().callerProcessDefinitionId).isNull()
        assertThat(activeBuildingBlockActivities()).containsExactly("socratesSkipped")
    }

    @Test
    fun `should map a case configuration value into the building block document`() {
        linkBuildingBlockToCaseProcess(
            inputMappings = listOf(BuildingBlockInputMapping(source = "config:socratesEnabled", target = "communicatie"))
        )
        setEnvironmentValue("nee")

        startCaseViaCallActivity()

        val buildingBlockDocument = runWithoutAuthorization {
            documentService.get(buildingBlockInstance().documentId.toString())
        } as JsonSchemaDocument
        assertThat(buildingBlockDocument.content().asJson().get("communicatie").asText()).isEqualTo("nee")
    }

    @Test
    fun `should resolve case configuration for a building block document id`() {
        linkBuildingBlockToCaseProcess()
        setEnvironmentValue("nee")
        startCaseViaCallActivity()

        val values = runWithoutAuthorization {
            valueResolverService.resolveValues(
                buildingBlockInstance().documentId.toString(),
                listOf("config:socratesEnabled")
            )
        }

        assertThat(values).containsEntry("config:socratesEnabled", "nee")
    }

    private fun linkBuildingBlockToCaseProcess(inputMappings: List<BuildingBlockInputMapping> = emptyList()) {
        val caseProcessDefinitionId = repositoryService.createProcessDefinitionQuery()
            .processDefinitionKey(CASE_PROCESS_KEY)
            .latestVersion()
            .singleResult()
            ?.id
            ?: throw IllegalStateException("Process definition '$CASE_PROCESS_KEY' not deployed")

        processLinkRepository.save(
            BuildingBlockProcessLink(
                id = UUID.randomUUID(),
                processDefinitionId = caseProcessDefinitionId,
                activityId = CALL_ACTIVITY_ID,
                activityType = ActivityTypeWithEventName.CALL_ACTIVITY_START,
                buildingBlockDefinitionId = BUILDING_BLOCK_DEFINITION_ID,
                pluginConfigurationMappings = emptyMap(),
                inputMappings = inputMappings,
                outputMappings = emptyList(),
            )
        )
    }

    private fun setEnvironmentValue(value: String) {
        runWithoutAuthorization {
            caseConfigurationService.setEnvironmentValue(CASE_DEFINITION_ID, CONFIGURATION_KEY, value)
        }
    }

    private fun startCaseViaCallActivity() {
        val result = runWithoutAuthorization {
            processDocumentService.newDocumentAndStartProcess(
                NewDocumentAndStartProcessRequest(
                    CASE_PROCESS_KEY,
                    NewDocumentRequest(
                        CASE_DEFINITION_ID.key,
                        CASE_DEFINITION_ID.key,
                        CASE_DEFINITION_ID.versionTag.toString(),
                        objectMapper.createObjectNode()
                    )
                )
            )
        }
        assertThat(result.errors()).isEmpty()
        assertThat(buildingBlockInstance().callerProcessDefinitionId).isNotNull()
    }

    private fun createCaseDocument(): UUID {
        return runWithoutAuthorization {
            documentService.createDocument(
                NewDocumentRequest(
                    CASE_DEFINITION_ID.key,
                    CASE_DEFINITION_ID.key,
                    CASE_DEFINITION_ID.versionTag.toString(),
                    objectMapper.createObjectNode()
                )
            )
        }.resultingDocument()
            .orElseThrow { IllegalStateException("Case document not created") }
            .id()
            .getId()
    }

    private fun buildingBlockInstance(): BuildingBlockInstance = buildingBlockInstanceRepository.findAll().single()

    private fun activeBuildingBlockActivities(): List<String> {
        val processInstance = runtimeService.createProcessInstanceQuery()
            .processInstanceBusinessKey(buildingBlockInstance().documentId.toString())
            .processDefinitionKey(BUILDING_BLOCK_PROCESS_KEY)
            .singleResult()
        return runtimeService.getActiveActivityIds(processInstance.id)
    }

    private companion object {
        val CASE_DEFINITION_ID: CaseDefinitionId = CaseDefinitionId.of("bb-case", "1.0.0")
        val BUILDING_BLOCK_DEFINITION_ID: BuildingBlockDefinitionId = BuildingBlockDefinitionId.of("bezwaar", "1.0.0")
        const val CASE_PROCESS_KEY = "building-block-config-main"
        const val BUILDING_BLOCK_PROCESS_KEY = "building-block-config-process"
        const val CALL_ACTIVITY_ID = "callActivity"
        const val CONFIGURATION_KEY = "socratesEnabled"
    }
}
