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
import com.ritense.buildingblock.exception.BuildingBlockDefinitionReference.Owner
import com.ritense.buildingblock.repository.AddBuildingBlockConfigurationRepository
import com.ritense.buildingblock.repository.BuildingBlockInstanceRepository
import com.ritense.buildingblock.repository.BuildingBlockProcessLinkRepository
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.buildingblock.repository.RemoveBuildingBlockConfigurationRepository
import com.ritense.case.repository.StartableItemRepository
import com.ritense.case.web.rest.dto.StartableItemType
import com.ritense.form.repository.FormDefinitionRepository
import com.ritense.form.repository.FormProcessLinkRepository
import com.ritense.processdocument.repository.ProcessDefinitionCaseDefinitionRepository
import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.valtimo.contract.blueprint.migration.BlueprintMigrationId
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.service.OperatonProcessService.DETACHED_PROCESS_DEFINITION_PREFIX
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.RuntimeService
import org.operaton.bpm.engine.repository.ProcessDefinition

class BuildingBlockDefinitionUsageFinder(
    private val caseDefinitionBuildingBlockLinkRepository: CaseDefinitionBuildingBlockLinkRepository,
    private val startableItemRepository: StartableItemRepository,
    private val buildingBlockProcessLinkRepository: BuildingBlockProcessLinkRepository,
    private val buildingBlockInstanceRepository: BuildingBlockInstanceRepository,
    private val processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val formDefinitionRepository: FormDefinitionRepository,
    private val formProcessLinkRepository: FormProcessLinkRepository,
    private val addBuildingBlockConfigurationRepository: AddBuildingBlockConfigurationRepository,
    private val removeBuildingBlockConfigurationRepository: RemoveBuildingBlockConfigurationRepository,
    private val repositoryService: RepositoryService,
    private val runtimeService: RuntimeService,
    private val detachedProcessDefinitionFinder: DetachedBuildingBlockProcessDefinitionFinder,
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
        val formProcessLinks = findFormProcessLinkReferences(id)
        val migrationPlans = findMigrationPlanReferences(id)
        val instanceCount = buildingBlockInstanceRepository.countByDefinitionId(id)
        val instances = if (instanceCount > 0) listOf(BuildingBlockDefinitionReference.Instances(instanceCount)) else emptyList()

        return caseLinks + startableItems + processLinks + formProcessLinks + migrationPlans + instances
    }

    private fun findProcessLinkReferences(id: BuildingBlockDefinitionId): List<BuildingBlockDefinitionReference.ProcessLink> {
        val processLinks = buildingBlockProcessLinkRepository.findAllByBuildingBlockDefinitionId(id)
        if (processLinks.isEmpty()) return emptyList()

        val processDefinitions = findProcessDefinitions(processLinks.map { it.processDefinitionId })
        val blockingLinks = processLinks.filter { link ->
            processDefinitions[link.processDefinitionId]?.let { canStillCall(it) } ?: false
        }
        if (blockingLinks.isEmpty()) return emptyList()

        val owners = findProcessOwners(blockingLinks.map { it.processDefinitionId }.distinct())
        return blockingLinks.map {
            val processDefinition = processDefinitions.getValue(it.processDefinitionId)
            BuildingBlockDefinitionReference.ProcessLink(
                processDefinitionId = it.processDefinitionId,
                activityId = it.activityId,
                processDefinitionKey = processDefinition.key,
                processDefinitionName = processDefinition.name,
                owner = owners[it.processDefinitionId],
            )
        }
    }

    private fun canStillCall(processDefinition: ProcessDefinition): Boolean {
        if (processDefinition.versionTag?.startsWith(DETACHED_PROCESS_DEFINITION_PREFIX) != true) return true
        // Not .active(): a suspended instance reaches the call activity once it is resumed
        return runtimeService.createProcessInstanceQuery().processDefinitionId(processDefinition.id).count() > 0
    }

    private fun findFormProcessLinkReferences(
        id: BuildingBlockDefinitionId
    ): List<BuildingBlockDefinitionReference.FormProcessLink> {
        val forms = formDefinitionRepository.findAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag)
            .associateBy { requireNotNull(it.id) }
        if (forms.isEmpty()) return emptyList()
        val formProcessLinks = formProcessLinkRepository.findByFormDefinitionIdIn(forms.keys)
        if (formProcessLinks.isEmpty()) return emptyList()

        val ownProcessDefinitionIds = processDefinitionBuildingBlockDefinitionRepository
            .findAllByIdBuildingBlockDefinitionId(id)
            .map { it.id.processDefinitionId.id }
            .toSet()
        val ownDetachedVersionTags = detachedProcessDefinitionFinder.ownVersionTags(id)
        val processDefinitions = findProcessDefinitions(formProcessLinks.map { it.processDefinitionId })

        return formProcessLinks
            .filter { it.processDefinitionId !in ownProcessDefinitionIds }
            .filter { processDefinitions[it.processDefinitionId]?.versionTag !in ownDetachedVersionTags }
            .map {
                val processDefinition = processDefinitions[it.processDefinitionId]
                BuildingBlockDefinitionReference.FormProcessLink(
                    formName = forms.getValue(it.formDefinitionId).name,
                    processDefinitionId = it.processDefinitionId,
                    activityId = it.activityId,
                    processDefinitionKey = processDefinition?.key,
                    processDefinitionName = processDefinition?.name,
                )
            }
    }

    private fun findMigrationPlanReferences(
        id: BuildingBlockDefinitionId
    ): List<BuildingBlockDefinitionReference.MigrationPlan> {
        val versionTag = id.versionTag.toString()
        val adding = addBuildingBlockConfigurationRepository.findAll()
            .filter { plan -> plan.instructions.any { it.buildingBlockKey == id.key && it.buildingBlockVersionTag == versionTag } }
            .map { it.id }
        val removing = removeBuildingBlockConfigurationRepository.findAll()
            .filter { plan -> plan.instructions.any { it.buildingBlockKey == id.key && it.buildingBlockVersionTag == versionTag } }
            .map { it.id }

        return (adding + removing)
            .distinct()
            .filterNot { it.blueprintType == BlueprintType.BUILDING_BLOCK && it.key == id.key && it.versionTag == id.versionTag }
            .map { BuildingBlockDefinitionReference.MigrationPlan(ownerOf(it), it.migrationKey) }
    }

    private fun ownerOf(migrationId: BlueprintMigrationId) = Owner(
        when (migrationId.blueprintType) {
            BlueprintType.CASE -> Owner.Type.CASE_DEFINITION
            BlueprintType.BUILDING_BLOCK -> Owner.Type.BUILDING_BLOCK
        },
        migrationId.key,
        migrationId.versionTag.toString(),
    )

    private fun findProcessDefinitions(processDefinitionIds: Collection<String>): Map<String, ProcessDefinition> =
        repositoryService.createProcessDefinitionQuery()
            .processDefinitionIdIn(*processDefinitionIds.distinct().toTypedArray())
            .list()
            .associateBy { it.id }

    private fun findProcessOwners(processDefinitionIds: Collection<String>): Map<String, Owner> {
        val buildingBlockOwners = processDefinitionBuildingBlockDefinitionRepository
            .findAllByIdProcessDefinitionIdIdIn(processDefinitionIds)
            .associate {
                val buildingBlockDefinitionId = it.id.buildingBlockDefinitionId
                it.id.processDefinitionId.id to Owner(
                    Owner.Type.BUILDING_BLOCK,
                    buildingBlockDefinitionId.key,
                    buildingBlockDefinitionId.versionTag.toString()
                )
            }
        val caseOwners = processDefinitionCaseDefinitionRepository
            .findAllByIdProcessDefinitionIdIdIn(processDefinitionIds)
            .associate {
                val caseDefinitionId = it.id.caseDefinitionId
                it.id.processDefinitionId.id to Owner(
                    Owner.Type.CASE_DEFINITION,
                    caseDefinitionId.key,
                    caseDefinitionId.versionTag.toString()
                )
            }
        return buildingBlockOwners + caseOwners
    }
}
