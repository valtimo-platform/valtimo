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

import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.service.OperatonProcessService
import org.springframework.transaction.annotation.Transactional

/**
 * Building blocks a case definition references, directly or nested.
 *
 * @property roots building blocks referenced by the case definition itself
 * @property nested every building block in the tree, mapped to the building blocks its processes reference
 */
data class BuildingBlockDependencyGraph(
    val roots: Set<BuildingBlockDefinitionId>,
    val nested: Map<BuildingBlockDefinitionId, Set<BuildingBlockDefinitionId>>,
) {
    val all: Set<BuildingBlockDefinitionId>
        get() = nested.keys

    fun parentsOf(id: BuildingBlockDefinitionId): Set<BuildingBlockDefinitionId> =
        nested.filterValues { id in it }.keys

    /**
     * Leaves first, so a building block is never ordered before the building blocks nested in it.
     * Cycles are cut at the first revisit.
     */
    fun leavesFirst(): List<BuildingBlockDefinitionId> {
        val ordered = LinkedHashSet<BuildingBlockDefinitionId>()
        val visiting = mutableSetOf<BuildingBlockDefinitionId>()

        fun visit(id: BuildingBlockDefinitionId) {
            if (id in ordered || !visiting.add(id)) return
            nested[id].orEmpty().forEach(::visit)
            ordered.add(id)
        }

        nested.keys.sortedBy { it.toString() }.forEach(::visit)
        return ordered.toList()
    }
}

open class BuildingBlockDependencyResolver(
    private val operatonProcessService: OperatonProcessService,
    private val processLinkService: ProcessLinkService,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val caseDefinitionBuildingBlockLinkRepository: CaseDefinitionBuildingBlockLinkRepository,
) {

    @Transactional(readOnly = true)
    open fun resolve(caseDefinitionId: CaseDefinitionId): BuildingBlockDependencyGraph {
        val adHocReferenced = caseDefinitionBuildingBlockLinkRepository
            .findAllByCaseDefinitionId(caseDefinitionId)
            .map { it.buildingBlockDefinitionId }
        val roots = (processReferencedBuildingBlockIds(caseDefinitionId) + adHocReferenced).toSet()

        val nested = mutableMapOf<BuildingBlockDefinitionId, Set<BuildingBlockDefinitionId>>()
        val queue = ArrayDeque(roots)
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            if (id in nested) continue
            val children = nestedBuildingBlockIds(id)
            nested[id] = children
            queue.addAll(children.filterNot { it in nested })
        }

        return BuildingBlockDependencyGraph(roots, nested)
    }

    private fun nestedBuildingBlockIds(buildingBlockId: BuildingBlockDefinitionId): Set<BuildingBlockDefinitionId> =
        processDefinitionBuildingBlockDefinitionRepository
            .findAllByIdBuildingBlockDefinitionId(buildingBlockId)
            .asSequence()
            .flatMap { link -> buildingBlockIdsLinkedFrom(link.id.processDefinitionId.id) }
            .toSet()

    private fun processReferencedBuildingBlockIds(caseDefinitionId: CaseDefinitionId): Set<BuildingBlockDefinitionId> =
        operatonProcessService.getDeployedDefinitions(caseDefinitionId)
            .asSequence()
            .flatMap { def -> buildingBlockIdsLinkedFrom(def.id) }
            .toSet()

    private fun buildingBlockIdsLinkedFrom(processDefinitionId: String): Sequence<BuildingBlockDefinitionId> =
        processLinkService.getProcessLinks(processDefinitionId)
            .asSequence()
            .filter { it.processLinkType == BuildingBlockProcessLink.PROCESS_LINK_TYPE }
            .map { (it as BuildingBlockProcessLink).buildingBlockDefinitionId }
}
