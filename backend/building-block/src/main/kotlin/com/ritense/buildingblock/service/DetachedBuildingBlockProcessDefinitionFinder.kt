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

import com.ritense.case_.repository.CaseDefinitionRepository
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.service.OperatonProcessService.DETACHED_PROCESS_DEFINITION_PREFIX
import com.ritense.valtimo.service.OperatonProcessService.detachedVersionTag
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.RuntimeService
import org.operaton.bpm.engine.repository.ProcessDefinition

class DetachedBuildingBlockProcessDefinitionFinder(
    private val repositoryService: RepositoryService,
    private val caseDefinitionRepository: CaseDefinitionRepository,
    private val runtimeService: RuntimeService,
) {
    fun findAll(id: BuildingBlockDefinitionId): List<ProcessDefinition> =
        ownVersionTags(id).flatMap { repositoryService.createProcessDefinitionQuery().versionTag(it).list() }

    fun ownVersionTags(id: BuildingBlockDefinitionId): Set<String> {
        val unprefixed = DETACHED_PROCESS_DEFINITION_PREFIX + id
        return if (caseDefinitionRepository.existsByIdKey(id.key)) {
            setOf(detachedVersionTag(id))
        } else {
            setOf(detachedVersionTag(id), unprefixed)
        }
    }

    /** A link in a process that no longer exists, or in a replaced process with no instances left, can never run again. */
    fun canNeverRunAgain(processDefinition: ProcessDefinition?): Boolean =
        processDefinition == null ||
            processDefinition.versionTag?.startsWith(DETACHED_PROCESS_DEFINITION_PREFIX) == true &&
            instanceCount(processDefinition.id) == 0L

    // Not .active(): a suspended instance continues once it is resumed
    fun instanceCount(processDefinitionId: String): Long =
        runtimeService.createProcessInstanceQuery().processDefinitionId(processDefinitionId).count()
}
