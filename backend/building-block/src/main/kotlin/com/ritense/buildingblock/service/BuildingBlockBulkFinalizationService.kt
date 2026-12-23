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

import com.ritense.authorization.Action
import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.request.EntityAuthorizationRequest
import com.ritense.buildingblock.domain.definition.BuildingBlockDefinition
import com.ritense.buildingblock.repository.BuildingBlockDefinitionRepository
import com.ritense.buildingblock.repository.BuildingBlockProcessLinkRepository
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.buildingblock.web.rest.dto.BuildingBlockFinalizationItemDto
import com.ritense.buildingblock.web.rest.dto.BuildingBlockFinalizationPreviewDto
import com.ritense.buildingblock.web.rest.dto.BuildingBlockReferenceDto
import com.ritense.buildingblock.web.rest.dto.BuildingBlockUsageDto
import com.ritense.buildingblock.web.rest.dto.BuildingBlockUsageType
import com.ritense.buildingblock.web.rest.dto.FinalizeBuildingBlocksResultDto
import com.ritense.case.service.CaseDefinitionService
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.processdocument.repository.ProcessDefinitionCaseDefinitionRepository
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionChecker
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.contract.utils.SecurityUtils
import io.github.oshai.kotlinlogging.KotlinLogging
import org.operaton.bpm.engine.RepositoryService
import org.springframework.data.repository.findByIdOrNull
import org.springframework.transaction.annotation.Transactional

/**
 * Finalizes every draft building block a draft case definition references, nested ones included.
 *
 * All-or-nothing: one blocked building block stops the whole run. A building block version can be shared with
 * other case definitions and building blocks, so the preview lists those consumers: finalizing locks it for them too.
 */
open class BuildingBlockBulkFinalizationService(
    private val dependencyResolver: BuildingBlockDependencyResolver,
    private val buildingBlockDefinitionRepository: BuildingBlockDefinitionRepository,
    private val buildingBlockProcessLinkRepository: BuildingBlockProcessLinkRepository,
    private val caseDefinitionBuildingBlockLinkRepository: CaseDefinitionBuildingBlockLinkRepository,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
    private val caseDefinitionService: CaseDefinitionService,
    private val repositoryService: RepositoryService,
    private val buildingBlockDefinitionChecker: BuildingBlockDefinitionChecker,
    private val authorizationService: AuthorizationService,
) {

    @Transactional(readOnly = true)
    open fun preview(caseDefinitionId: CaseDefinitionId): BuildingBlockFinalizationPreviewDto {
        denyAuthorization()
        caseDefinitionService.getCaseDefinition(caseDefinitionId)
        return buildPreview(caseDefinitionId)
    }

    @Transactional
    open fun finalize(
        caseDefinitionId: CaseDefinitionId,
        confirmed: Set<BuildingBlockDefinitionId>,
    ): FinalizeBuildingBlocksResultDto {
        denyAuthorization()
        buildingBlockDefinitionChecker.assertCanUpdateGlobalConfiguration()
        val caseDefinition = caseDefinitionService.getCaseDefinition(caseDefinitionId)
        require(!caseDefinition.final) {
            "Failed to finalize building blocks. Case definition '$caseDefinitionId' is already final."
        }

        val graph = dependencyResolver.resolve(caseDefinitionId)
        val definitions = loadDefinitions(graph.all)
        val preview = buildPreview(caseDefinitionId, graph, definitions)
        if (!preview.finalizable) {
            throw BuildingBlocksNotFinalizableException(preview)
        }

        val drafts = preview.buildingBlocks.map { BuildingBlockDefinitionId(it.key, it.versionTag) }.toSet()
        if (drafts != confirmed) {
            throw BuildingBlockFinalizationSelectionChangedException(preview)
        }

        val finalized = graph.leavesFirst()
            .filter { it in drafts }
            .map { id ->
                buildingBlockDefinitionRepository.save(definitions.getValue(id).copy(final = true))
                logger.info {
                    "User '${SecurityUtils.getCurrentUserLogin()}' finalized building block '$id' " +
                        "as part of finalizing the building blocks of case definition '$caseDefinitionId'"
                }
                BuildingBlockReferenceDto.from(id)
            }

        return FinalizeBuildingBlocksResultDto(finalized)
    }

    private fun buildPreview(caseDefinitionId: CaseDefinitionId): BuildingBlockFinalizationPreviewDto {
        val graph = dependencyResolver.resolve(caseDefinitionId)
        return buildPreview(caseDefinitionId, graph, loadDefinitions(graph.all))
    }

    private fun buildPreview(
        caseDefinitionId: CaseDefinitionId,
        graph: BuildingBlockDependencyGraph,
        definitions: Map<BuildingBlockDefinitionId, BuildingBlockDefinition>,
    ): BuildingBlockFinalizationPreviewDto {
        val ownBlockers = graph.all.associateWith { id -> ownBlockers(definitions[id]) }
        val blocked = transitivelyBlocked(graph, ownBlockers.filterValues { it.isNotEmpty() }.keys)

        val items = graph.leavesFirst()
            .filter { id -> definitions[id]?.final != true }
            .map { id ->
                val blockers = ownBlockers.getValue(id).toMutableList()
                if (graph.nested[id].orEmpty().any { it in blocked }) {
                    blockers += NESTED_BUILDING_BLOCK_BLOCKED
                }
                BuildingBlockFinalizationItemDto(
                    key = id.key,
                    versionTag = id.versionTag.toString(),
                    name = definitions[id]?.name,
                    nestedIn = graph.parentsOf(id).map(BuildingBlockReferenceDto::from),
                    usedBy = externalUsages(id, caseDefinitionId, graph.all),
                    blockers = blockers,
                )
            }

        return BuildingBlockFinalizationPreviewDto(
            finalizable = items.none { it.blockers.isNotEmpty() },
            alreadyFinalCount = graph.all.count { definitions[it]?.final == true },
            buildingBlocks = items,
        )
    }

    private fun loadDefinitions(ids: Set<BuildingBlockDefinitionId>): Map<BuildingBlockDefinitionId, BuildingBlockDefinition> =
        buildingBlockDefinitionRepository.findAllById(ids).associateBy { it.id }

    private fun ownBlockers(definition: BuildingBlockDefinition?): List<String> {
        if (definition == null) return listOf(BUILDING_BLOCK_NOT_FOUND)
        if (definition.final) return emptyList()
        return if (hasDraftProcess(definition.id)) listOf(PROCESS_DEFINITION_IN_DRAFT) else emptyList()
    }

    private fun hasDraftProcess(id: BuildingBlockDefinitionId): Boolean {
        val processDefinitionIds = processDefinitionBuildingBlockDefinitionRepository
            .findAllByIdBuildingBlockDefinitionId(id)
            .map { it.id.processDefinitionId.id }
        if (processDefinitionIds.isEmpty()) return false
        return repositoryService.createProcessDefinitionQuery()
            .processDefinitionIdIn(*processDefinitionIds.toTypedArray())
            .suspended()
            .count() > 0
    }

    /**
     * Blocked building blocks plus every building block that has one nested in it, at any depth.
     */
    private fun transitivelyBlocked(
        graph: BuildingBlockDependencyGraph,
        rootCauses: Set<BuildingBlockDefinitionId>,
    ): Set<BuildingBlockDefinitionId> {
        val blocked = rootCauses.toMutableSet()
        val queue = ArrayDeque(rootCauses)
        while (queue.isNotEmpty()) {
            graph.parentsOf(queue.removeFirst())
                .filter { blocked.add(it) }
                .forEach(queue::addLast)
        }
        return blocked
    }

    private fun externalUsages(
        id: BuildingBlockDefinitionId,
        caseDefinitionId: CaseDefinitionId,
        tree: Set<BuildingBlockDefinitionId>,
    ): List<BuildingBlockUsageDto> {
        val caseDefinitionIds = mutableSetOf<CaseDefinitionId>()
        val buildingBlockIds = mutableSetOf<BuildingBlockDefinitionId>()
        val globalProcessDefinitionIds = mutableSetOf<String>()

        caseDefinitionBuildingBlockLinkRepository.findAllByBuildingBlockDefinitionId(id)
            .mapTo(caseDefinitionIds) { it.caseDefinitionId }

        buildingBlockProcessLinkRepository.findAllByBuildingBlockDefinitionId(id)
            .map { it.processDefinitionId }
            .distinct()
            .forEach { processDefinitionId ->
                val caseOwner = processDefinitionCaseDefinitionRepository
                    .findByIdProcessDefinitionId(ProcessDefinitionId.of(processDefinitionId))
                val buildingBlockOwners = processDefinitionBuildingBlockDefinitionRepository
                    .findAllByIdProcessDefinitionIdId(processDefinitionId)
                when {
                    caseOwner != null -> caseDefinitionIds += caseOwner.id.caseDefinitionId
                    buildingBlockOwners.isNotEmpty() ->
                        buildingBlockOwners.mapTo(buildingBlockIds) { it.id.buildingBlockDefinitionId }
                    else -> globalProcessDefinitionIds += processDefinitionId
                }
            }

        caseDefinitionIds -= caseDefinitionId
        buildingBlockIds -= tree

        return caseUsages(caseDefinitionIds) + buildingBlockUsages(buildingBlockIds) +
            globalProcessUsages(globalProcessDefinitionIds)
    }

    private fun caseUsages(ids: Set<CaseDefinitionId>) = ids
        .mapNotNull { caseDefinitionService.findCaseDefinition(it) }
        .sortedWith(compareBy({ it.id.key }, { it.id.versionTag }))
        .map {
            BuildingBlockUsageDto(
                BuildingBlockUsageType.CASE_DEFINITION, it.id.key, it.id.versionTag.toString(), it.name, it.final
            )
        }

    private fun buildingBlockUsages(ids: Set<BuildingBlockDefinitionId>) =
        buildingBlockDefinitionRepository.findAllById(ids)
            .sortedWith(compareBy({ it.id.key }, { it.id.versionTag }))
            .map {
                BuildingBlockUsageDto(
                    BuildingBlockUsageType.BUILDING_BLOCK, it.id.key, it.id.versionTag.toString(), it.name, it.final
                )
            }

    private fun globalProcessUsages(processDefinitionIds: Set<String>): List<BuildingBlockUsageDto> {
        if (processDefinitionIds.isEmpty()) return emptyList()
        return repositoryService.createProcessDefinitionQuery()
            .processDefinitionIdIn(*processDefinitionIds.toTypedArray())
            .list()
            .distinctBy { it.key }
            .sortedBy { it.key }
            .map {
                BuildingBlockUsageDto(BuildingBlockUsageType.PROCESS_DEFINITION, it.key, null, it.name, !it.isSuspended)
            }
    }

    private fun denyAuthorization() {
        authorizationService.requirePermission(
            EntityAuthorizationRequest(BuildingBlockDefinition::class.java, Action.deny())
        )
    }

    companion object {
        const val BUILDING_BLOCK_NOT_FOUND = "BUILDING_BLOCK_NOT_FOUND"
        const val PROCESS_DEFINITION_IN_DRAFT = "PROCESS_DEFINITION_IN_DRAFT"
        const val NESTED_BUILDING_BLOCK_BLOCKED = "NESTED_BUILDING_BLOCK_BLOCKED"

        private val logger = KotlinLogging.logger {}
    }
}

class BuildingBlocksNotFinalizableException(
    val preview: BuildingBlockFinalizationPreviewDto,
) : RuntimeException("One or more building blocks cannot be finalized")

class BuildingBlockFinalizationSelectionChangedException(
    val preview: BuildingBlockFinalizationPreviewDto,
) : RuntimeException("The building blocks to finalize changed since they were confirmed")
