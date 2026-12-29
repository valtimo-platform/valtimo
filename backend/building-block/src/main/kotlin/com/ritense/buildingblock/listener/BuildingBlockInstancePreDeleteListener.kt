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

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.buildingblock.domain.instance.BuildingBlockInstance
import com.ritense.buildingblock.repository.BuildingBlockInstanceRepository
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.document.service.DocumentService
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.event.BuildingBlockDefinitionPreDeleteEvent
import com.ritense.valtimo.contract.event.BuildingBlockDefinitionPreDeleteEvent.Companion.INSTANCES_ORDER
import org.springframework.context.event.EventListener
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Transactional
@Service
@SkipComponentScan
class BuildingBlockInstancePreDeleteListener(
    private val buildingBlockInstanceRepository: BuildingBlockInstanceRepository,
    private val documentService: DocumentService,
) {

    @Order(INSTANCES_ORDER)
    @EventListener(BuildingBlockDefinitionPreDeleteEvent::class)
    fun handleBuildingBlockDefinitionPreDeleteEvent(event: BuildingBlockDefinitionPreDeleteEvent) {
        val deleted = mutableSetOf<UUID>()
        buildingBlockInstanceRepository.findAllByDefinitionId(event.buildingBlockDefinitionId)
            .forEach { deleteWithNestedInstances(it, deleted) }
    }

    private fun deleteWithNestedInstances(instance: BuildingBlockInstance, deleted: MutableSet<UUID>) {
        if (!deleted.add(instance.id)) return
        buildingBlockInstanceRepository.findAllByParentBuildingBlockInstanceId(instance.id)
            .forEach { deleteWithNestedInstances(it, deleted) }
        buildingBlockInstanceRepository.delete(instance)
        runWithoutAuthorization {
            documentService.deleteDocument(JsonSchemaDocumentId.existingId(instance.documentId))
        }
    }
}
