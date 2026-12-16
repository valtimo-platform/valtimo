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

import com.ritense.buildingblock.exception.BuildingBlockDefinitionReference
import com.ritense.buildingblock.exception.BuildingBlockDefinitionReference.ProcessOwner
import com.ritense.buildingblock.repository.BuildingBlockInstanceRepository
import com.ritense.buildingblock.repository.BuildingBlockProcessLinkRepository
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.case.repository.StartableItemRepository
import com.ritense.case.web.rest.dto.StartableItemType
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.processdocument.repository.ProcessDefinitionCaseDefinitionRepository
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import org.operaton.bpm.engine.RepositoryService

class BuildingBlockDefinitionUsageFinder(
    private val caseDefinitionBuildingBlockLinkRepository: CaseDefinitionBuildingBlockLinkRepository,
    private val startableItemRepository: StartableItemRepository,
    private val buildingBlockProcessLinkRepository: BuildingBlockProcessLinkRepository,
    private val buildingBlockInstanceRepository: BuildingBlockInstanceRepository,
    private val processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val repositoryService: RepositoryService,
) {
    fun findReferences(id: BuildingBlockDefinitionId): List<BuildingBlockDefinitionReference> {
        val caseLinks = caseDefinitionBuildingBlockLinkRepository.findAllByBuildingBlockDefinitionId(id)
            .map {
                BuildingBlockDefinitionReference.CaseLink(
                    it.caseDefinitionId.key,
                    it.caseDefinitionId.versionTag.toString()
                )
            }
        val startableItems = startableItemRepository
            .findAllByIdItemTypeAndIdItemKeyAndIdItemVersionTag(
                StartableItemType.BUILDING_BLOCK,
                id.key,
                id.versionTag.toString()
            )
            .map {
                BuildingBlockDefinitionReference.StartableItem(
                    it.id.caseDefinitionId.key,
                    it.id.caseDefinitionId.versionTag.toString()
                )
            }
        val processLinks = findProcessLinkReferences(id)
        val instanceCount = buildingBlockInstanceRepository.countByDefinitionId(id)
        val instances = if (instanceCount > 0) listOf(BuildingBlockDefinitionReference.Instances(instanceCount)) else emptyList()

        return caseLinks + startableItems + processLinks + instances
    }

    private fun findProcessLinkReferences(id: BuildingBlockDefinitionId): List<BuildingBlockDefinitionReference.ProcessLink> {
        val processLinks = buildingBlockProcessLinkRepository.findAllByBuildingBlockDefinitionId(id)
        if (processLinks.isEmpty()) return emptyList()

        val processDefinitionIds = processLinks.map { it.processDefinitionId }.distinct()
        val processDefinitions = repositoryService.createProcessDefinitionQuery()
            .processDefinitionIdIn(*processDefinitionIds.toTypedArray())
            .list()
            .associateBy { it.id }
        val owners = processDefinitionIds.associateWith { findProcessOwner(it) }

        return processLinks.map {
            val processDefinition = processDefinitions[it.processDefinitionId]
            BuildingBlockDefinitionReference.ProcessLink(
                processDefinitionId = it.processDefinitionId,
                activityId = it.activityId,
                processDefinitionKey = processDefinition?.key,
                processDefinitionName = processDefinition?.name,
                owner = owners[it.processDefinitionId],
            )
        }
    }

    private fun findProcessOwner(processDefinitionId: String): ProcessOwner? {
        processDefinitionCaseDefinitionRepository.findByIdProcessDefinitionId(ProcessDefinitionId.of(processDefinitionId))
            ?.let {
                val caseDefinitionId = it.id.caseDefinitionId
                return ProcessOwner(ProcessOwner.Type.CASE_DEFINITION, caseDefinitionId.key, caseDefinitionId.versionTag.toString())
            }
        return processDefinitionBuildingBlockDefinitionRepository.findFirstByIdProcessDefinitionIdId(processDefinitionId)
            ?.let {
                val buildingBlockDefinitionId = it.id.buildingBlockDefinitionId
                ProcessOwner(
                    ProcessOwner.Type.BUILDING_BLOCK,
                    buildingBlockDefinitionId.key,
                    buildingBlockDefinitionId.versionTag.toString()
                )
            }
    }
}
