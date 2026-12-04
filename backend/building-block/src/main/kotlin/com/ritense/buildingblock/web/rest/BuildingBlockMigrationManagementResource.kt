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

import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import com.ritense.authorization.annotation.RunWithoutAuthorization
import com.ritense.case_.service.migration.CaseMigrationService
import com.ritense.case_.service.migration.MigrationExecutionStatusDto
import com.ritense.case_.service.migration.MigrationPlanExporter
import com.ritense.case_.service.migration.MigrationPlanImporter
import com.ritense.case_.service.migration.MigrationPlanManagementDto
import com.ritense.case_.service.migration.MigrationSuggestionService
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.blueprint.migration.BlueprintMigrationId
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.domain.ValtimoMediaType.APPLICATION_JSON_UTF8_VALUE
import com.ritense.valtimo.contract.endpoint.EndpointDescription
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

/** Building block counterpart of the case migration management API, over the same blueprint-agnostic services. */
@RestController
@SkipComponentScan
@RequestMapping(
    "/api/management/v1/building-block/{key}/version/{versionTag}/migration",
    produces = [APPLICATION_JSON_UTF8_VALUE]
)
class BuildingBlockMigrationManagementResource(
    private val caseMigrationService: CaseMigrationService,
    private val migrationPlanImporter: MigrationPlanImporter,
    private val migrationPlanExporter: MigrationPlanExporter,
    private val migrationSuggestionService: MigrationSuggestionService,
) {

    /** A best-effort pre-filled plan for this building block version. A source with a different key is legal — that is how one building block replaces another. */
    @EndpointDescription(
        en = "Suggest a building block migration plan (management)",
        nl = "Bouwblokmigratieplan voorstellen (beheer)",
    )
    @RunWithoutAuthorization
    @GetMapping("/suggestion")
    fun suggestMigrationPlan(
        @PathVariable key: String,
        @PathVariable versionTag: String,
        @RequestParam(required = false) sourceKey: String?,
        @RequestParam(required = false) sourceVersionTag: String?,
    ): ResponseEntity<JsonNode> {
        val target = BuildingBlockDefinitionId(key, versionTag)
        val source = sourceVersionTag?.takeUnless { it.isBlank() }?.let {
            BuildingBlockDefinitionId(sourceKey?.takeUnless { candidate -> candidate.isBlank() } ?: key, it)
        }
        return ResponseEntity.ok(migrationSuggestionService.suggestPlan(target, source))
    }

    @EndpointDescription(
        en = "Suggest an activity mapping for a building block migration plan (management)",
        nl = "Activiteitkoppeling voor bouwblokmigratieplan voorstellen (beheer)",
    )
    @RunWithoutAuthorization
    @GetMapping("/suggestion/activity-mapping")
    fun suggestActivityMapping(
        @PathVariable key: String,
        @PathVariable versionTag: String,
        @RequestParam sourceProcessDefinitionId: String,
        @RequestParam targetProcessDefinitionId: String,
    ): ResponseEntity<Map<String, String>> {
        return ResponseEntity.ok(
            migrationSuggestionService.suggestActivityMapping(
                sourceProcessDefinitionId,
                targetProcessDefinitionId,
            )
        )
    }

    /** The incompatible pairs of a proposed activity mapping. An inspection endpoint — always 200; the plan save is what rejects. */
    @EndpointDescription(
        en = "Validate an activity mapping for a building block migration plan (management)",
        nl = "Activiteitkoppeling voor bouwblokmigratieplan valideren (beheer)",
    )
    @RunWithoutAuthorization
    @PostMapping("/suggestion/activity-mapping/validate")
    fun validateActivityMapping(
        @PathVariable key: String,
        @PathVariable versionTag: String,
        @RequestParam sourceProcessDefinitionId: String,
        @RequestParam targetProcessDefinitionId: String,
        @RequestBody activityMapping: Map<String, String>,
    ): ResponseEntity<Map<String, List<String>>> {
        return ResponseEntity.ok(
            migrationSuggestionService.findInvalidActivityMappings(
                sourceProcessDefinitionId,
                targetProcessDefinitionId,
                activityMapping,
            )
        )
    }

    /** A best-effort suggestion for one nested building-block entry. The owner is the blueprint whose call activity declares the block, which two levels down is the block in between. */
    @EndpointDescription(
        en = "Suggest a building block entry for a building block migration plan (management)",
        nl = "Bouwbloklemma voor bouwblokmigratieplan voorstellen (beheer)",
    )
    @RunWithoutAuthorization
    @GetMapping("/suggestion/building-block")
    fun suggestBuildingBlockEntry(
        @PathVariable key: String,
        @PathVariable versionTag: String,
        @RequestParam buildingBlockKey: String,
        @RequestParam buildingBlockVersionTag: String,
        @RequestParam(defaultValue = "add") mode: String,
        @RequestParam(required = false) sourceKey: String?,
        @RequestParam(required = false) sourceVersionTag: String?,
    ): ResponseEntity<JsonNode> {
        val target = BuildingBlockDefinitionId(key, versionTag)
        val source = sourceVersionTag?.takeUnless { it.isBlank() }?.let {
            BuildingBlockDefinitionId(sourceKey?.takeUnless { candidate -> candidate.isBlank() } ?: key, it)
        }
        val nested = BuildingBlockDefinitionId(buildingBlockKey, buildingBlockVersionTag)
        val removing = mode == "remove"
        val owner = migrationSuggestionService.entryOwnerOf(if (removing) source ?: target else target, nested)
        val suggestion = if (removing) {
            migrationSuggestionService.suggestBuildingBlockEntry(nested, owner)
        } else {
            // A hijack takes over a process the owner is still running — which is the one the target version handed to the block.
            val running = migrationSuggestionService.runningOwnerOf(owner, target, source)
            migrationSuggestionService.suggestBuildingBlockEntry(owner, nested, running)
        }
        suggestion.set("owner", migrationSuggestionService.describeEntryOwner(owner))
        return ResponseEntity.ok(suggestion)
    }

    /** The block versions this version links, which an `addBuildingBlock` entry must name; given a source, every block an instance of it can carry, which is what a `removeBuildingBlock` entry may name. */
    @EndpointDescription(
        en = "List the building blocks linked to a building block definition version (management)",
        nl = "Bouwblokken gekoppeld aan een bouwblokversie ophalen (beheer)",
    )
    @RunWithoutAuthorization
    @GetMapping("/suggestion/building-block/linked")
    fun getLinkedBuildingBlocks(
        @PathVariable key: String,
        @PathVariable versionTag: String,
        @RequestParam(required = false) sourceKey: String?,
        @RequestParam(required = false) sourceVersionTag: String?,
    ): ResponseEntity<JsonNode> {
        val source = sourceVersionTag?.takeUnless { it.isBlank() }?.let { sourceVersion ->
            BuildingBlockDefinitionId(sourceKey?.takeUnless { it.isBlank() } ?: key, sourceVersion)
        }
        return ResponseEntity.ok(
            if (source == null) {
                migrationSuggestionService.describeLinkedBuildingBlocks(BuildingBlockDefinitionId(key, versionTag))
            } else {
                migrationSuggestionService.describeCarriedBuildingBlocks(source)
            }
        )
    }

    @EndpointDescription(
        en = "List building block migration plans (management)",
        nl = "Bouwblokmigratieplannen ophalen (beheer)",
    )
    @RunWithoutAuthorization
    @GetMapping
    fun getMigrationPlans(
        @PathVariable key: String,
        @PathVariable versionTag: String,
    ): ResponseEntity<List<MigrationPlanManagementDto>> {
        return ResponseEntity.ok(caseMigrationService.getPlans(BuildingBlockDefinitionId(key, versionTag)))
    }

    @EndpointDescription(
        en = "Get a building block migration plan (management)",
        nl = "Bouwblokmigratieplan ophalen (beheer)",
    )
    @RunWithoutAuthorization
    @GetMapping("/{migrationKey}")
    fun getMigrationPlan(
        @PathVariable key: String,
        @PathVariable versionTag: String,
        @PathVariable migrationKey: String,
    ): ResponseEntity<JsonNode> {
        val json = migrationPlanExporter.getPlanJson(migrationId(key, versionTag, migrationKey))
        return if (json != null) ResponseEntity.ok(json) else ResponseEntity.notFound().build()
    }

    @EndpointDescription(
        en = "Save a building block migration plan (management)",
        nl = "Bouwblokmigratieplan opslaan (beheer)",
    )
    @RunWithoutAuthorization
    @PostMapping
    fun saveMigrationPlan(
        @PathVariable key: String,
        @PathVariable versionTag: String,
        @RequestBody plan: JsonNode,
    ): ResponseEntity<List<MigrationPlanManagementDto>> {
        val blueprintId = BuildingBlockDefinitionId(key, versionTag)
        // As on the case save path: the validators and the importer refuse a malformed plan, and it is the caller's plan that is wrong.
        val problems = asBadRequestOnInvalidPlan { migrationSuggestionService.findPlanProblems(blueprintId, plan) }
        if (problems.isNotEmpty()) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Migration plan cannot be saved: ${problems.joinToString("; ")}",
            )
        }
        asBadRequestOnInvalidPlan { migrationPlanImporter.deploy(blueprintId, plan) }
        return ResponseEntity.ok(caseMigrationService.getPlans(blueprintId))
    }

    @EndpointDescription(
        en = "Delete a building block migration plan (management)",
        nl = "Bouwblokmigratieplan verwijderen (beheer)",
    )
    @RunWithoutAuthorization
    @DeleteMapping("/{migrationKey}")
    fun deleteMigrationPlan(
        @PathVariable key: String,
        @PathVariable versionTag: String,
        @PathVariable migrationKey: String,
    ): ResponseEntity<Void> {
        caseMigrationService.deletePlan(migrationId(key, versionTag, migrationKey))
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build()
    }

    /** How far this plan has got, in instances applied to. No `start` or `dry-run`: a building block plan is applied by the case migration that moves its block, never run. */
    @EndpointDescription(
        en = "Get the status of a building block migration run (management)",
        nl = "Status van een bouwblokmigratie ophalen (beheer)",
    )
    @RunWithoutAuthorization
    @GetMapping("/{migrationKey}/status")
    fun getMigrationStatus(
        @PathVariable key: String,
        @PathVariable versionTag: String,
        @PathVariable migrationKey: String,
    ): ResponseEntity<MigrationExecutionStatusDto> {
        val migrationId = migrationId(key, versionTag, migrationKey)
        return ResponseEntity.ok(caseMigrationService.getStatus(migrationId))
    }

    /** Run [block], answering 400 rather than 500 when it is the plan that is wrong — the validators and the importer both refuse a bad plan with `require` or fail to read a malformed section with a [JacksonException], which Spring would otherwise render as a server fault. */
    private fun <T> asBadRequestOnInvalidPlan(block: () -> T): T =
        try {
            block()
        } catch (e: IllegalArgumentException) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, e.message, e)
        } catch (e: JacksonException) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, e.message, e)
        }

    private fun migrationId(key: String, versionTag: String, migrationKey: String) =
        BlueprintMigrationId.from(BuildingBlockDefinitionId(key, versionTag), migrationKey)
}
