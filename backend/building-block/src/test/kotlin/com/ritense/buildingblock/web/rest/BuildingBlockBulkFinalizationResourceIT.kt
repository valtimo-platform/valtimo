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
import com.ritense.buildingblock.BaseIntegrationTest
import com.ritense.buildingblock.domain.CaseDefinitionBuildingBlockLink
import com.ritense.buildingblock.domain.definition.BuildingBlockDefinition
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.case.service.CaseDefinitionService
import com.ritense.case_.domain.definition.CaseDefinition
import com.ritense.case_.repository.CaseDefinitionRepository
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.util.UUID

class BuildingBlockBulkFinalizationResourceIT @Autowired constructor(
    private val mockMvc: MockMvc,
    private val caseDefinitionRepository: CaseDefinitionRepository,
    private val caseDefinitionService: CaseDefinitionService,
    private val linkRepository: CaseDefinitionBuildingBlockLinkRepository,
) : BaseIntegrationTest() {

    private val suffix = UUID.randomUUID().toString().take(8)
    private val caseA = CaseDefinitionId.of("bulk-a-$suffix", "1.0.0")
    private val caseB = CaseDefinitionId.of("bulk-b-$suffix", "1.0.0")
    private val sharedBlock = BuildingBlockDefinitionId("bulk-shared-$suffix", "1.0.0")
    private val ownBlock = BuildingBlockDefinitionId("bulk-own-$suffix", "1.0.0")
    private val finalBlock = BuildingBlockDefinitionId("bulk-final-$suffix", "1.0.0")
    private val links = mutableListOf<CaseDefinitionBuildingBlockLink>()

    private val basePath = "/api/management/v1/case-definition/${caseA.key}/version/1.0.0/building-block"

    @BeforeEach
    fun setUp() {
        caseDefinitionRepository.saveAll(
            listOf(
                CaseDefinition(id = caseA, name = "Bulk A", createdDate = null, final = false),
                CaseDefinition(id = caseB, name = "Bulk B", createdDate = null, final = false),
            )
        )
        buildingBlockDefinitionRepository.saveAll(
            listOf(
                BuildingBlockDefinition(id = sharedBlock, name = "Shared"),
                BuildingBlockDefinition(id = ownBlock, name = "Own"),
                BuildingBlockDefinition(id = finalBlock, name = "Final", final = true),
            )
        )
        links += linkRepository.saveAll(
            listOf(
                CaseDefinitionBuildingBlockLink(caseDefinitionId = caseA, buildingBlockDefinitionId = sharedBlock),
                CaseDefinitionBuildingBlockLink(caseDefinitionId = caseA, buildingBlockDefinitionId = ownBlock),
                CaseDefinitionBuildingBlockLink(caseDefinitionId = caseA, buildingBlockDefinitionId = finalBlock),
                CaseDefinitionBuildingBlockLink(caseDefinitionId = caseB, buildingBlockDefinitionId = sharedBlock),
            )
        )
    }

    @AfterEach
    fun tearDown() {
        linkRepository.deleteAll(links)
    }

    @Test
    @WithMockUser
    fun `preview lists the drafts and the other case definition that shares one`() {
        assertFalse(isFinalizable(caseA))

        mockMvc.get("$basePath/finalization-preview")
            .andExpect {
                status { isOk() }
                jsonPath("$.finalizable") { value(true) }
                jsonPath("$.alreadyFinalCount") { value(1) }
                jsonPath("$.buildingBlocks.length()") { value(2) }
                jsonPath("$.buildingBlocks[?(@.key == '${sharedBlock.key}')].usedBy[0].key") { value(caseB.key) }
                jsonPath("$.buildingBlocks[?(@.key == '${sharedBlock.key}')].usedBy[0].final") { value(false) }
                jsonPath("$.buildingBlocks[?(@.key == '${ownBlock.key}')].usedBy.length()") { value(0) }
            }
    }

    @Test
    @WithMockUser
    fun `finalize makes every draft final so the case definition can be finalized`() {
        mockMvc.post("$basePath/finalize") {
            contentType = MediaType.APPLICATION_JSON
            content = requestBody(sharedBlock, ownBlock)
        }.andExpect {
            status { isOk() }
            jsonPath("$.finalized.length()") { value(2) }
        }

        assertTrue(buildingBlockDefinitionRepository.findById(sharedBlock).get().final)
        assertTrue(buildingBlockDefinitionRepository.findById(ownBlock).get().final)
        assertTrue(isFinalizable(caseA))
    }

    @Test
    @WithMockUser
    fun `finalize returns 409 and changes nothing when the confirmed selection is stale`() {
        mockMvc.post("$basePath/finalize") {
            contentType = MediaType.APPLICATION_JSON
            content = requestBody(ownBlock)
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("BULK_FINALIZE_SELECTION_CHANGED") }
            jsonPath("$.preview.buildingBlocks.length()") { value(2) }
        }

        assertFalse(buildingBlockDefinitionRepository.findById(sharedBlock).get().final)
        assertFalse(buildingBlockDefinitionRepository.findById(ownBlock).get().final)
    }

    @Test
    @WithMockUser
    fun `finalize rejects a building block reference without a key`() {
        mockMvc.post("$basePath/finalize") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"buildingBlocks":[{"key":"","versionTag":"1.0.0"}]}"""
        }.andExpect {
            status { isBadRequest() }
        }

        assertFalse(buildingBlockDefinitionRepository.findById(ownBlock).get().final)
    }

    private fun isFinalizable(id: CaseDefinitionId) =
        runWithoutAuthorization { caseDefinitionService.isCaseDefinitionFinalizable(id).finalizable }

    private fun requestBody(vararg ids: BuildingBlockDefinitionId) =
        ids.joinToString(prefix = """{"buildingBlocks":[""", postfix = "]}") {
            """{"key":"${it.key}","versionTag":"${it.versionTag}"}"""
        }
}
