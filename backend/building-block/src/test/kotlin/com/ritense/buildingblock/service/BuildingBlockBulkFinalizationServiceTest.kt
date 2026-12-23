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

import com.ritense.authorization.AuthorizationService
import com.ritense.buildingblock.domain.CaseDefinitionBuildingBlockLink
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinition
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinitionId
import com.ritense.buildingblock.domain.definition.BuildingBlockDefinition
import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.repository.BuildingBlockDefinitionRepository
import com.ritense.buildingblock.repository.BuildingBlockProcessLinkRepository
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.buildingblock.service.BuildingBlockBulkFinalizationService.Companion.BUILDING_BLOCK_NOT_FOUND
import com.ritense.buildingblock.service.BuildingBlockBulkFinalizationService.Companion.NESTED_BUILDING_BLOCK_BLOCKED
import com.ritense.buildingblock.service.BuildingBlockBulkFinalizationService.Companion.PROCESS_DEFINITION_IN_DRAFT
import com.ritense.buildingblock.web.rest.dto.BuildingBlockUsageType
import com.ritense.case.service.CaseDefinitionService
import com.ritense.case_.domain.definition.CaseDefinition
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.processdocument.repository.ProcessDefinitionCaseDefinitionRepository
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionChecker
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Answers
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.repository.ProcessDefinitionQuery

class BuildingBlockBulkFinalizationServiceTest {

    private val dependencyResolver = mock<BuildingBlockDependencyResolver>()
    private val definitionRepository = mock<BuildingBlockDefinitionRepository>()
    private val processLinkRepository = mock<BuildingBlockProcessLinkRepository>()
    private val caseLinkRepository = mock<CaseDefinitionBuildingBlockLinkRepository>()
    private val processBuildingBlockRepository = mock<ProcessDefinitionBuildingBlockDefinitionRepository>()
    private val processCaseRepository = mock<ProcessDefinitionCaseDefinitionRepository>()
    private val caseDefinitionService = mock<CaseDefinitionService>()
    private val repositoryService = mock<RepositoryService>()
    private val definitionChecker = mock<BuildingBlockDefinitionChecker>()
    private val authorizationService = mock<AuthorizationService>()
    private val processDefinitionQuery = mock<ProcessDefinitionQuery>(defaultAnswer = Answers.RETURNS_SELF)

    private lateinit var service: BuildingBlockBulkFinalizationService

    private val caseId = CaseDefinitionId.of("case-a", "2.0.0")
    private val otherCaseId = CaseDefinitionId.of("case-b", "1.0.0")
    private val parent = BuildingBlockDefinitionId("parent", "1.0.0")
    private val shared = BuildingBlockDefinitionId("shared", "1.0.0")
    private val alreadyFinal = BuildingBlockDefinitionId("final", "1.0.0")

    @BeforeEach
    fun setUp() {
        service = BuildingBlockBulkFinalizationService(
            dependencyResolver,
            definitionRepository,
            processLinkRepository,
            caseLinkRepository,
            processBuildingBlockRepository,
            processCaseRepository,
            caseDefinitionService,
            repositoryService,
            definitionChecker,
            authorizationService,
        )
        whenever(repositoryService.createProcessDefinitionQuery()).thenReturn(processDefinitionQuery)
        whenever(caseDefinitionService.getCaseDefinition(caseId)).thenReturn(caseDefinition(caseId, final = false))
        whenever(caseDefinitionService.findCaseDefinition(otherCaseId)).thenReturn(caseDefinition(otherCaseId, final = false))
        whenever(processLinkRepository.findAllByBuildingBlockDefinitionId(any())).thenReturn(emptyList())
        whenever(caseLinkRepository.findAllByBuildingBlockDefinitionId(any())).thenReturn(emptyList())
        whenever(processBuildingBlockRepository.findAllByIdBuildingBlockDefinitionId(any())).thenReturn(emptyList())
        whenever(definitionRepository.save(any<BuildingBlockDefinition>())).thenAnswer { it.arguments[0] }

        whenever(dependencyResolver.resolve(caseId)).thenReturn(
            BuildingBlockDependencyGraph(
                roots = setOf(parent),
                nested = mapOf(
                    parent to setOf(shared, alreadyFinal),
                    shared to emptySet(),
                    alreadyFinal to emptySet(),
                )
            )
        )
        givenDefinitions(definition(parent), definition(shared), definition(alreadyFinal, final = true))
    }

    @Test
    fun `preview lists drafts leaves first and leaves final building blocks out`() {
        val preview = service.preview(caseId)

        assertTrue(preview.finalizable)
        assertEquals(1, preview.alreadyFinalCount)
        assertEquals(listOf("shared", "parent"), preview.buildingBlocks.map { it.key })
        assertEquals(listOf("parent"), preview.buildingBlocks.first().nestedIn.map { it.key })
    }

    @Test
    fun `preview lists other case definitions and building blocks that use the same version`() {
        whenever(caseLinkRepository.findAllByBuildingBlockDefinitionId(shared)).thenReturn(
            listOf(
                CaseDefinitionBuildingBlockLink(caseDefinitionId = otherCaseId, buildingBlockDefinitionId = shared),
                CaseDefinitionBuildingBlockLink(caseDefinitionId = caseId, buildingBlockDefinitionId = shared),
            )
        )
        val outsideParent = BuildingBlockDefinitionId("outside", "3.0.0")
        val processLink = mock<BuildingBlockProcessLink>()
        whenever(processLink.processDefinitionId).thenReturn("outside-process:1")
        whenever(processLinkRepository.findAllByBuildingBlockDefinitionId(shared)).thenReturn(listOf(processLink))
        whenever(processBuildingBlockRepository.findAllByIdProcessDefinitionIdId("outside-process:1")).thenReturn(
            listOf(
                ProcessDefinitionBuildingBlockDefinition(
                    ProcessDefinitionBuildingBlockDefinitionId(ProcessDefinitionId.of("outside-process:1"), outsideParent),
                    true
                )
            )
        )
        whenever(definitionRepository.findAllById(setOf(outsideParent)))
            .thenReturn(listOf(definition(outsideParent, final = true)))

        val usedBy = service.preview(caseId).buildingBlocks.first { it.key == "shared" }.usedBy

        assertEquals(
            listOf(BuildingBlockUsageType.CASE_DEFINITION to "case-b", BuildingBlockUsageType.BUILDING_BLOCK to "outside"),
            usedBy.map { it.type to it.key }
        )
        assertFalse(usedBy[0].final)
        assertTrue(usedBy[1].final)
    }

    @Test
    fun `a draft process blocks the building block and every building block it is nested in`() {
        givenDraftProcessIn(shared)

        val preview = service.preview(caseId)

        assertFalse(preview.finalizable)
        val blockers = preview.buildingBlocks.associate { it.key to it.blockers }
        assertEquals(listOf(PROCESS_DEFINITION_IN_DRAFT), blockers["shared"])
        assertEquals(listOf(NESTED_BUILDING_BLOCK_BLOCKED), blockers["parent"])
    }

    @Test
    fun `a missing building block is reported as blocker`() {
        givenDefinitions(definition(parent), definition(alreadyFinal, final = true))

        val preview = service.preview(caseId)

        assertFalse(preview.finalizable)
        assertEquals(listOf(BUILDING_BLOCK_NOT_FOUND), preview.buildingBlocks.first { it.key == "shared" }.blockers)
    }

    @Test
    fun `finalize saves every draft leaves first and leaves final building blocks untouched`() {
        val result = service.finalize(caseId, setOf(parent, shared))

        val captor = argumentCaptor<BuildingBlockDefinition>()
        verify(definitionRepository, times(2)).save(captor.capture())
        assertEquals(listOf(shared, parent), captor.allValues.map { it.id })
        assertTrue(captor.allValues.all { it.final })
        assertEquals(listOf("shared", "parent"), result.finalized.map { it.key })
    }

    @Test
    fun `finalize saves nothing when one building block is blocked`() {
        givenDraftProcessIn(shared)

        val ex = assertThrows<BuildingBlocksNotFinalizableException> { service.finalize(caseId, setOf(parent, shared)) }

        assertFalse(ex.preview.finalizable)
        verify(definitionRepository, never()).save(any<BuildingBlockDefinition>())
    }

    @Test
    fun `finalize saves nothing when the drafts differ from what was confirmed`() {
        assertThrows<BuildingBlockFinalizationSelectionChangedException> { service.finalize(caseId, setOf(parent)) }

        verify(definitionRepository, never()).save(any<BuildingBlockDefinition>())
    }

    @Test
    fun `finalize refuses a final case definition`() {
        whenever(caseDefinitionService.getCaseDefinition(caseId)).thenReturn(caseDefinition(caseId, final = true))

        assertThrows<IllegalArgumentException> { service.finalize(caseId, setOf(parent, shared)) }

        verify(definitionRepository, never()).save(any<BuildingBlockDefinition>())
    }

    @Test
    fun `finalize requires an environment that allows configuration changes`() {
        whenever(definitionChecker.assertCanUpdateGlobalConfiguration()).thenThrow(IllegalArgumentException("no drafts"))

        assertThrows<IllegalArgumentException> { service.finalize(caseId, setOf(parent, shared)) }

        verify(definitionRepository, never()).save(any<BuildingBlockDefinition>())
    }

    @Test
    fun `leaves first ordering terminates on a cycle`() {
        val a = BuildingBlockDefinitionId("a", "1.0.0")
        val b = BuildingBlockDefinitionId("b", "1.0.0")

        val order = BuildingBlockDependencyGraph(setOf(a), mapOf(a to setOf(b), b to setOf(a))).leavesFirst()

        assertEquals(setOf(a, b), order.toSet())
    }

    private fun givenDefinitions(vararg definitions: BuildingBlockDefinition) {
        doReturn(definitions.toList()).whenever(definitionRepository).findAllById(setOf(parent, shared, alreadyFinal))
    }

    private fun givenDraftProcessIn(id: BuildingBlockDefinitionId) {
        whenever(processBuildingBlockRepository.findAllByIdBuildingBlockDefinitionId(id)).thenReturn(
            listOf(
                ProcessDefinitionBuildingBlockDefinition(
                    ProcessDefinitionBuildingBlockDefinitionId(ProcessDefinitionId.of("draft-process:1"), id),
                    true
                )
            )
        )
        whenever(processDefinitionQuery.count()).thenReturn(1L)
    }

    private fun definition(id: BuildingBlockDefinitionId, final: Boolean = false) =
        BuildingBlockDefinition(id = id, name = "Block ${id.key}", final = final)

    private fun caseDefinition(id: CaseDefinitionId, final: Boolean) =
        CaseDefinition(id = id, name = "Case ${id.key}", createdDate = null, final = final)
}
