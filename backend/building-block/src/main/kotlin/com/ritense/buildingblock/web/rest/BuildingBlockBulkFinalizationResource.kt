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

package com.ritense.buildingblock.web.rest

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.buildingblock.service.BuildingBlockBulkFinalizationService
import com.ritense.buildingblock.service.BuildingBlockFinalizationSelectionChangedException
import com.ritense.buildingblock.service.BuildingBlocksNotFinalizableException
import com.ritense.buildingblock.web.rest.dto.BuildingBlockFinalizationPreviewDto
import com.ritense.buildingblock.web.rest.dto.FinalizeBuildingBlocksRequestDto
import com.ritense.buildingblock.web.rest.dto.FinalizeBuildingBlocksResultDto
import com.ritense.logging.LoggableResource
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.contract.domain.ValtimoMediaType.APPLICATION_JSON_UTF8_VALUE
import com.ritense.valtimo.contract.endpoint.EndpointDescription
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@SkipComponentScan
@RequestMapping(
    "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/building-block",
    produces = [APPLICATION_JSON_UTF8_VALUE]
)
class BuildingBlockBulkFinalizationResource(
    private val bulkFinalizationService: BuildingBlockBulkFinalizationService,
) {

    @EndpointDescription(
        en = "Preview finalizing all building blocks of a case definition",
        nl = "Voorbeeld van het definitief maken van alle bouwblokken van een dossierdefinitie",
    )
    @GetMapping("/finalization-preview")
    fun preview(
        @LoggableResource("caseDefinitionKey") @PathVariable caseDefinitionKey: String,
        @LoggableResource("caseDefinitionVersionTag") @PathVariable caseDefinitionVersionTag: String,
    ): ResponseEntity<BuildingBlockFinalizationPreviewDto> {
        val caseDefinitionId = CaseDefinitionId.of(caseDefinitionKey, caseDefinitionVersionTag)
        return ResponseEntity.ok(runWithoutAuthorization { bulkFinalizationService.preview(caseDefinitionId) })
    }

    @EndpointDescription(
        en = "Finalize all building blocks of a case definition",
        nl = "Alle bouwblokken van een dossierdefinitie definitief maken",
    )
    @PostMapping("/finalize", consumes = [APPLICATION_JSON_UTF8_VALUE])
    fun finalize(
        @LoggableResource("caseDefinitionKey") @PathVariable caseDefinitionKey: String,
        @LoggableResource("caseDefinitionVersionTag") @PathVariable caseDefinitionVersionTag: String,
        @Valid @RequestBody request: FinalizeBuildingBlocksRequestDto,
    ): ResponseEntity<FinalizeBuildingBlocksResultDto> {
        val caseDefinitionId = CaseDefinitionId.of(caseDefinitionKey, caseDefinitionVersionTag)
        val confirmed = request.buildingBlocks.map { it.toId() }.toSet()
        return ResponseEntity.ok(runWithoutAuthorization { bulkFinalizationService.finalize(caseDefinitionId, confirmed) })
    }

    @ExceptionHandler(BuildingBlocksNotFinalizableException::class)
    fun handleNotFinalizable(ex: BuildingBlocksNotFinalizableException) =
        ResponseEntity.status(HttpStatus.BAD_REQUEST).body(FinalizationErrorDto(NOT_FINALIZABLE, ex.preview))

    @ExceptionHandler(BuildingBlockFinalizationSelectionChangedException::class)
    fun handleSelectionChanged(ex: BuildingBlockFinalizationSelectionChangedException) =
        ResponseEntity.status(HttpStatus.CONFLICT).body(FinalizationErrorDto(SELECTION_CHANGED, ex.preview))

    data class FinalizationErrorDto(
        val code: String,
        val preview: BuildingBlockFinalizationPreviewDto,
    )

    companion object {
        const val NOT_FINALIZABLE = "BUILDING_BLOCKS_NOT_FINALIZABLE"
        const val SELECTION_CHANGED = "BULK_FINALIZE_SELECTION_CHANGED"
    }
}
