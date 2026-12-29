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

package com.ritense.buildingblock.web.rest.dto

import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank

data class BuildingBlockReferenceDto(
    @field:NotBlank
    val key: String,
    @field:NotBlank
    val versionTag: String,
) {
    fun toId(): BuildingBlockDefinitionId = BuildingBlockDefinitionId(key, versionTag)

    companion object {
        fun from(id: BuildingBlockDefinitionId) = BuildingBlockReferenceDto(id.key, id.versionTag.toString())
    }
}

enum class BuildingBlockUsageType {
    CASE_DEFINITION,
    BUILDING_BLOCK,
    PROCESS_DEFINITION,
}

/**
 * A consumer outside the requested case definition's tree that also uses a building block version.
 */
data class BuildingBlockUsageDto(
    val type: BuildingBlockUsageType,
    val key: String,
    val versionTag: String?,
    val name: String?,
    val final: Boolean,
)

data class BuildingBlockFinalizationItemDto(
    val key: String,
    val versionTag: String,
    val name: String?,
    val nestedIn: List<BuildingBlockReferenceDto>,
    val usedBy: List<BuildingBlockUsageDto>,
    val blockers: List<String>,
)

data class BuildingBlockFinalizationPreviewDto(
    val finalizable: Boolean,
    val alreadyFinalCount: Int,
    val buildingBlocks: List<BuildingBlockFinalizationItemDto>,
)

data class FinalizeBuildingBlocksRequestDto(
    @field:Valid
    val buildingBlocks: List<BuildingBlockReferenceDto>,
)

data class FinalizeBuildingBlocksResultDto(
    val finalized: List<BuildingBlockReferenceDto>,
)
