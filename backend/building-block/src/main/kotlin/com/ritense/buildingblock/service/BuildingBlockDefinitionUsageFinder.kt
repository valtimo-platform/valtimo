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
import com.ritense.buildingblock.repository.BuildingBlockInstanceRepository
import com.ritense.buildingblock.repository.BuildingBlockProcessLinkRepository
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.case.repository.StartableItemRepository
import com.ritense.case.web.rest.dto.StartableItemType
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId

class BuildingBlockDefinitionUsageFinder(
    private val caseDefinitionBuildingBlockLinkRepository: CaseDefinitionBuildingBlockLinkRepository,
    private val startableItemRepository: StartableItemRepository,
    private val buildingBlockProcessLinkRepository: BuildingBlockProcessLinkRepository,
    private val buildingBlockInstanceRepository: BuildingBlockInstanceRepository,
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
        val processLinks = buildingBlockProcessLinkRepository.findAllByBuildingBlockDefinitionId(id)
            .map { BuildingBlockDefinitionReference.ProcessLink(it.processDefinitionId, it.activityId) }
        val instanceCount = buildingBlockInstanceRepository.countByDefinitionId(id)
        val instances = if (instanceCount > 0) listOf(BuildingBlockDefinitionReference.Instances(instanceCount)) else emptyList()

        return caseLinks + startableItems + processLinks + instances
    }
}
