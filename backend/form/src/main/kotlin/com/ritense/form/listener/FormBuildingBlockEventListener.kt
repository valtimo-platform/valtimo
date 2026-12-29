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

package com.ritense.form.listener

import com.ritense.authorization.annotation.RunWithoutAuthorization
import com.ritense.form.repository.FormDefinitionRepository
import com.ritense.form.service.FormDefinitionUsageGuard
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.valtimo.contract.event.BuildingBlockDefinitionPreDeleteEvent
import com.ritense.valtimo.contract.event.BuildingBlockDefinitionPreDeleteEvent.Companion.CONTENT_ORDER
import org.springframework.context.event.EventListener
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Transactional
@Component
@SkipComponentScan
class FormBuildingBlockEventListener(
    private val formDefinitionRepository: FormDefinitionRepository,
    private val formDefinitionUsageGuard: FormDefinitionUsageGuard,
) {

    @Order(CONTENT_ORDER)
    @RunWithoutAuthorization
    @EventListener(BuildingBlockDefinitionPreDeleteEvent::class)
    fun handleBuildingBlockDefinitionPreDeleteEvent(event: BuildingBlockDefinitionPreDeleteEvent) {
        val id = event.buildingBlockDefinitionId
        formDefinitionRepository.findAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag)
            .mapNotNull { it.id }
            .sorted()
            .forEach { formDefinitionUsageGuard.lockAndAssertNotInUse(it) }
        formDefinitionRepository.deleteAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag)
    }
}
