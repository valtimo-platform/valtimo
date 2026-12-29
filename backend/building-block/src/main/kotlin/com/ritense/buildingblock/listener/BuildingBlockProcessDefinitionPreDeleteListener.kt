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

package com.ritense.buildingblock.listener

import com.ritense.authorization.annotation.RunWithoutAuthorization
import com.ritense.buildingblock.repository.BuildingBlockProcessLinkRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.buildingblock.service.BuildingBlockDecisionService
import com.ritense.buildingblock.service.BuildingBlockDefinitionProcessDefinitionService
import com.ritense.buildingblock.service.DetachedBuildingBlockProcessDefinitionFinder
import com.ritense.form.repository.FormDefinitionRepository
import com.ritense.form.repository.FormProcessLinkRepository
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.event.BuildingBlockDefinitionPreDeleteEvent
import com.ritense.valtimo.contract.event.BuildingBlockDefinitionPreDeleteEvent.Companion.PROCESS_DEFINITIONS_ORDER
import com.ritense.valtimo.service.OperatonProcessService
import org.operaton.bpm.engine.RepositoryService
import org.springframework.context.event.EventListener
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Transactional
@Service
@SkipComponentScan
class BuildingBlockProcessDefinitionPreDeleteListener(
    private val processDefinitionService: BuildingBlockDefinitionProcessDefinitionService,
    private val decisionService: BuildingBlockDecisionService,
    private val detachedProcessDefinitionFinder: DetachedBuildingBlockProcessDefinitionFinder,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val buildingBlockProcessLinkRepository: BuildingBlockProcessLinkRepository,
    private val operatonProcessService: OperatonProcessService,
    private val processLinkService: ProcessLinkService,
    private val repositoryService: RepositoryService,
    private val formDefinitionRepository: FormDefinitionRepository,
    private val formProcessLinkRepository: FormProcessLinkRepository,
) {

    @Order(PROCESS_DEFINITIONS_ORDER)
    @RunWithoutAuthorization
    @EventListener(BuildingBlockDefinitionPreDeleteEvent::class)
    fun handleBuildingBlockDefinitionPreDeleteEvent(event: BuildingBlockDefinitionPreDeleteEvent) {
        val id = event.buildingBlockDefinitionId
        val detachedProcessDefinitions = detachedProcessDefinitionFinder.findAll(id)
        val deploymentIds = linkedDeploymentIds(id) + detachedProcessDefinitions.map { it.deploymentId }

        processDefinitionService.deleteAllFor(id)
        detachedProcessDefinitions.forEach {
            operatonProcessService.deleteProcessDefinition(it.id)
            processLinkService.deleteProcessLinksForProcessDefinition(it.id)
        }
        buildingBlockProcessLinkRepository.findAllByBuildingBlockDefinitionId(id)
            .forEach { processLinkService.deleteProcessLink(it.id) }
        deleteFormProcessLinksThatCanNeverRunAgain(id)
        deleteEmptyDeployments(deploymentIds)
        // Processes first: decision cleanup refuses a deployment that still holds process definitions
        decisionService.deleteAllFor(id)
    }

    private fun linkedDeploymentIds(id: BuildingBlockDefinitionId): Set<String> {
        val processDefinitionIds = processDefinitionBuildingBlockDefinitionRepository
            .findAllByIdBuildingBlockDefinitionId(id)
            .map { it.id.processDefinitionId.id }
        if (processDefinitionIds.isEmpty()) return emptySet()
        return repositoryService.createProcessDefinitionQuery()
            .processDefinitionIdIn(*processDefinitionIds.toTypedArray())
            .list()
            .map { it.deploymentId }
            .toSet()
    }

    private fun deleteFormProcessLinksThatCanNeverRunAgain(id: BuildingBlockDefinitionId) {
        val formDefinitionIds = formDefinitionRepository
            .findAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag)
            .mapNotNull { it.id }
        if (formDefinitionIds.isEmpty()) return
        val formProcessLinks = formProcessLinkRepository.findByFormDefinitionIdIn(formDefinitionIds)
        if (formProcessLinks.isEmpty()) return

        val processDefinitions = repositoryService.createProcessDefinitionQuery()
            .processDefinitionIdIn(*formProcessLinks.map { it.processDefinitionId }.distinct().toTypedArray())
            .list()
            .associateBy { it.id }
        formProcessLinks
            .filter { detachedProcessDefinitionFinder.canNeverRunAgain(processDefinitions[it.processDefinitionId]) }
            .forEach { processLinkService.deleteProcessLink(it.id) }
    }

    private fun deleteEmptyDeployments(deploymentIds: Set<String>) {
        deploymentIds
            .filter { repositoryService.createProcessDefinitionQuery().deploymentId(it).count() == 0L }
            .filter { repositoryService.createDecisionDefinitionQuery().deploymentId(it).count() == 0L }
            .forEach { repositoryService.deleteDeployment(it) }
    }
}
