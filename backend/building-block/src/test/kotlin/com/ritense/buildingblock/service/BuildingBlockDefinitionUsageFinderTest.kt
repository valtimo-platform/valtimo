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

import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinition
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinitionId
import com.ritense.buildingblock.exception.BuildingBlockDefinitionReference
import com.ritense.buildingblock.exception.BuildingBlockDefinitionReference.Owner
import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.repository.BuildingBlockProcessLinkRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.processdocument.domain.ProcessDefinitionCaseDefinition
import com.ritense.processdocument.domain.ProcessDefinitionCaseDefinitionId
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.processdocument.repository.ProcessDefinitionCaseDefinitionRepository
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Answers
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.repository.ProcessDefinition
import org.operaton.bpm.engine.repository.ProcessDefinitionQuery
import java.util.UUID

class BuildingBlockDefinitionUsageFinderTest {

    private val buildingBlockProcessLinkRepository = mock<BuildingBlockProcessLinkRepository>()
    private val processDefinitionCaseDefinitionRepository = mock<ProcessDefinitionCaseDefinitionRepository>()
    private val processDefinitionBuildingBlockDefinitionRepository =
        mock<ProcessDefinitionBuildingBlockDefinitionRepository>()
    private val repositoryService = mock<RepositoryService>()

    private val finder = BuildingBlockDefinitionUsageFinder(
        mock(),
        mock(),
        buildingBlockProcessLinkRepository,
        mock(),
        processDefinitionCaseDefinitionRepository,
        processDefinitionBuildingBlockDefinitionRepository,
        mock(),
        mock(),
        mock(),
        mock(),
        repositoryService,
        mock(),
        mock(),
    )

    @Test
    fun `should look up the owners of all calling processes in one query per owner type`() {
        val id = BuildingBlockDefinitionId.of("called-block", "1.0.0")
        val caseOwned = "case-process:1:1"
        val blockOwned = "block-process:1:2"
        val unowned = "loose-process:1:3"
        whenever(buildingBlockProcessLinkRepository.findAllByBuildingBlockDefinitionId(id))
            .thenReturn(listOf(processLink(id, caseOwned), processLink(id, blockOwned), processLink(id, unowned)))
        givenProcessDefinitions(caseOwned, blockOwned, unowned)
        val caseDefinitionId = CaseDefinitionId.of("owner-case", "2.0.0")
        val ownerBlockId = BuildingBlockDefinitionId.of("owner-block", "3.0.0")
        whenever(processDefinitionCaseDefinitionRepository.findAllByIdProcessDefinitionIdIdIn(any())).thenReturn(
            listOf(
                ProcessDefinitionCaseDefinition(
                    ProcessDefinitionCaseDefinitionId(ProcessDefinitionId.of(caseOwned), caseDefinitionId)
                )
            )
        )
        whenever(processDefinitionBuildingBlockDefinitionRepository.findAllByIdProcessDefinitionIdIdIn(any())).thenReturn(
            listOf(
                ProcessDefinitionBuildingBlockDefinition(
                    ProcessDefinitionBuildingBlockDefinitionId(ProcessDefinitionId.of(blockOwned), ownerBlockId)
                )
            )
        )

        val owners = finder.findReferences(id)
            .filterIsInstance<BuildingBlockDefinitionReference.ProcessLink>()
            .associate { it.processDefinitionId to it.owner }

        assertThat(owners).containsExactlyInAnyOrderEntriesOf(
            mapOf(
                caseOwned to Owner(Owner.Type.CASE_DEFINITION, "owner-case", "2.0.0"),
                blockOwned to Owner(Owner.Type.BUILDING_BLOCK, "owner-block", "3.0.0"),
                unowned to null,
            )
        )
        verify(processDefinitionCaseDefinitionRepository, times(1)).findAllByIdProcessDefinitionIdIdIn(any())
        verify(processDefinitionBuildingBlockDefinitionRepository, times(1)).findAllByIdProcessDefinitionIdIdIn(any())
    }

    private fun givenProcessDefinitions(vararg processDefinitionIds: String) {
        val processDefinitions = processDefinitionIds.map { processDefinitionId ->
            mock<ProcessDefinition> {
                on { id } doReturn processDefinitionId
                on { key } doReturn processDefinitionId.substringBefore(":")
            }
        }
        val query = mock<ProcessDefinitionQuery>(defaultAnswer = Answers.RETURNS_SELF)
        whenever(query.list()).thenReturn(processDefinitions)
        whenever(repositoryService.createProcessDefinitionQuery()).thenReturn(query)
    }

    private fun processLink(id: BuildingBlockDefinitionId, processDefinitionId: String) = BuildingBlockProcessLink(
        id = UUID.randomUUID(),
        processDefinitionId = processDefinitionId,
        activityId = "callActivity",
        activityType = ActivityTypeWithEventName.CALL_ACTIVITY_START,
        buildingBlockDefinitionId = id,
        pluginConfigurationMappings = emptyMap(),
    )
}
