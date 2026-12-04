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

package com.ritense.processlink.web.rest

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.processlink.BaseIntegrationTest
import com.ritense.processlink.domain.ActivityTypeWithEventName.SERVICE_TASK_START
import com.ritense.processlink.domain.TestProcessLink
import com.ritense.processlink.repository.ProcessLinkRepository
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.operaton.repository.OperatonProcessDefinitionRepository
import com.ritense.valtimo.service.OperatonProcessService
import com.ritense.valtimo.service.OperatonProcessService.DETACHED_PROCESS_DEFINITION_PREFIX
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.context.WebApplicationContext
import java.io.ByteArrayInputStream
import java.util.UUID

@Transactional
internal class ProcessDefinitionManagementResourceIT @Autowired constructor(
    private val webApplicationContext: WebApplicationContext,
    private val processLinkRepository: ProcessLinkRepository,
    private val operatonProcessService: OperatonProcessService,
    private val operatonProcessDefinitionRepository: OperatonProcessDefinitionRepository,
    private val repositoryService: RepositoryService,
) : BaseIntegrationTest() {

    lateinit var mockMvc: MockMvc

    @BeforeEach
    fun init() {
        mockMvc = MockMvcBuilders
            .webAppContextSetup(this.webApplicationContext)
            .build()
    }

    @Test
    fun `opening a global process lists only its global versions`() {
        val detachedId = runWithoutAuthorization {
            requireNotNull(deployProcess(null)) { "global copy to detach was not deployed" }
                .deployedProcessDefinitions.single().id
        }
        operatonProcessDefinitionRepository.setVersionTag(
            detachedId,
            "${DETACHED_PROCESS_DEFINITION_PREFIX}$BUILDING_BLOCK_ID_OLD"
        )
        val definitions = deploySharedKeyEverywhere()

        mockMvc.perform(
            get("/api/management/v1/process-definition/key/{processDefinitionKey}", PROCESS_KEY)
                .accept(MediaType.APPLICATION_JSON_VALUE)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].processDefinition.id").value(definitions.globalId))
            .andExpect(jsonPath("$[0].processDefinition.versionTag").doesNotExist())
    }

    @Test
    fun `deleting a global process keeps its case and building block versions`() {
        val definitions = deploySharedKeyEverywhere()
        runWithoutAuthorization {
            processLinkRepository.save(
                TestProcessLink(UUID.randomUUID(), definitions.caseDefinitionId, "start", SERVICE_TASK_START)
            )
            processLinkRepository.save(
                TestProcessLink(UUID.randomUUID(), definitions.buildingBlockId, "start", SERVICE_TASK_START)
            )
        }

        mockMvc.perform(delete("/api/management/v1/process-definition/key/{processDefinitionKey}", PROCESS_KEY))
            .andExpect(status().isNoContent)

        val remainingIds = repositoryService.createProcessDefinitionQuery()
            .processDefinitionKey(PROCESS_KEY)
            .list()
            .map { it.id }
        assertThat(remainingIds)
            .containsExactlyInAnyOrder(definitions.caseDefinitionId, definitions.buildingBlockId)
        assertThat(processLinkRepository.findByProcessDefinitionId(definitions.caseDefinitionId)).hasSize(1)
        assertThat(processLinkRepository.findByProcessDefinitionId(definitions.buildingBlockId)).hasSize(1)
    }

    private fun deploySharedKeyEverywhere(): SharedKeyDefinitions = runWithoutAuthorization {
        deployProcess(null)
        deployProcess(CASE_DEFINITION_ID)
        deployProcess(BUILDING_BLOCK_ID)
        SharedKeyDefinitions(
            globalId = definitionIdByVersionTag(null),
            caseDefinitionId = definitionIdByVersionTag("CD:$CASE_DEFINITION_ID"),
            buildingBlockId = definitionIdByVersionTag("BB:$BUILDING_BLOCK_ID"),
        )
    }

    private fun deployProcess(blueprintId: BlueprintId?) =
        operatonProcessService.deploy(blueprintId, "$PROCESS_KEY.bpmn", ByteArrayInputStream(BPMN.toByteArray()))

    private fun definitionIdByVersionTag(versionTag: String?): String {
        val query = repositoryService.createProcessDefinitionQuery().processDefinitionKey(PROCESS_KEY)
        return if (versionTag == null) {
            query.withoutVersionTag().singleResult().id
        } else {
            query.versionTag(versionTag).singleResult().id
        }
    }

    private data class SharedKeyDefinitions(
        val globalId: String,
        val caseDefinitionId: String,
        val buildingBlockId: String,
    )

    companion object {
        private const val PROCESS_KEY = "shared-key-process"
        private val CASE_DEFINITION_ID = CaseDefinitionId("autodeploy", "1.0.0")
        private val BUILDING_BLOCK_ID = BuildingBlockDefinitionId("shared-building-block", "1.0.0")
        private val BUILDING_BLOCK_ID_OLD = BuildingBlockDefinitionId("shared-building-block", "0.9.0")
        private val BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         targetNamespace="http://bpmn.io/schema/bpmn">
                <process id="$PROCESS_KEY" name="Shared key process" isExecutable="true">
                    <startEvent id="start" />
                    <endEvent id="end" />
                </process>
            </definitions>
        """.trimIndent()
    }
}
