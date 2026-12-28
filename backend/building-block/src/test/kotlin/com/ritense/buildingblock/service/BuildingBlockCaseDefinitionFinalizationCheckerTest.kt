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

import com.ritense.buildingblock.domain.CaseDefinitionBuildingBlockLink
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinition
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinitionId
import com.ritense.buildingblock.domain.definition.BuildingBlockDefinition
import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.repository.BuildingBlockDefinitionRepository
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.processlink.domain.ProcessLink
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.operaton.domain.OperatonProcessDefinition
import com.ritense.valtimo.service.OperatonProcessService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.Optional

class BuildingBlockCaseDefinitionFinalizationCheckerTest {

    private val operatonProcessService = mock<OperatonProcessService>()
    private val processLinkService = mock<ProcessLinkService>()
    private val definitionRepository = mock<BuildingBlockDefinitionRepository>()
    private val processBuildingBlockRepository = mock<ProcessDefinitionBuildingBlockDefinitionRepository>()
    private val caseLinkRepository = mock<CaseDefinitionBuildingBlockLinkRepository>()

    private val resolver = BuildingBlockDependencyResolver(
        operatonProcessService, processLinkService, processBuildingBlockRepository, caseLinkRepository
    )
    private val checker = BuildingBlockCaseDefinitionFinalizationChecker(
        operatonProcessService, processLinkService, definitionRepository, processBuildingBlockRepository, caseLinkRepository
    )

    private val caseId = CaseDefinitionId.of("case-a", "1.0.0")
    private val viaProcess = BuildingBlockDefinitionId("via-process", "1.0.0")
    private val adHoc = BuildingBlockDefinitionId("ad-hoc", "1.0.0")
    private val nested = BuildingBlockDefinitionId("nested", "1.0.0")
    private val deeplyNested = BuildingBlockDefinitionId("deeply-nested", "1.0.0")

    @Test
    fun `resolves building blocks from case processes, ad hoc links and every nesting level`() {
        givenCaseUses(process = setOf(viaProcess), adHoc = setOf(adHoc))
        givenNested(viaProcess, nested)
        givenNested(nested, deeplyNested)

        val graph = resolver.resolve(caseId)

        assertEquals(setOf(viaProcess, adHoc), graph.roots)
        assertEquals(setOf(viaProcess, adHoc, nested, deeplyNested), graph.all)
        assertEquals(setOf(nested), graph.parentsOf(deeplyNested))
    }

    @Test
    fun `ignores process links that are not building blocks`() {
        givenCaseUses(process = emptySet(), adHoc = emptySet())
        val formLink = mock<ProcessLink>()
        whenever(formLink.processLinkType).thenReturn("form")
        doReturn(listOf(formLink)).whenever(processLinkService).getProcessLinks("case-process:1")

        assertTrue(resolver.resolve(caseId).all.isEmpty())
    }

    @Test
    fun `resolving terminates when building blocks are nested in each other`() {
        givenCaseUses(process = setOf(viaProcess), adHoc = emptySet())
        givenNested(viaProcess, nested)
        givenNested(nested, viaProcess)

        assertEquals(setOf(viaProcess, nested), resolver.resolve(caseId).all)
    }

    @Test
    fun `a case definition without building blocks can be finalized`() {
        givenCaseUses(process = emptySet(), adHoc = emptySet())

        assertTrue(checker.check(caseId).finalizable)
    }

    @Test
    fun `a case definition with only final building blocks can be finalized`() {
        givenCaseUses(process = setOf(viaProcess), adHoc = setOf(adHoc))
        givenDefinitions(viaProcess to true, adHoc to true)

        assertTrue(checker.check(caseId).finalizable)
    }

    @Test
    fun `a draft nested in a final building block blocks the case definition`() {
        givenCaseUses(process = setOf(viaProcess), adHoc = emptySet())
        givenNested(viaProcess, nested)
        givenDefinitions(viaProcess to true, nested to false)

        val result = checker.check(caseId)

        assertFalse(result.finalizable)
        assertEquals("BUILDING_BLOCK_NOT_FINAL", result.code)
    }

    @Test
    fun `a missing building block blocks the case definition`() {
        givenCaseUses(process = emptySet(), adHoc = setOf(adHoc))
        whenever(definitionRepository.findById(adHoc)).thenReturn(Optional.empty())

        assertFalse(checker.check(caseId).finalizable)
    }

    private fun givenCaseUses(process: Set<BuildingBlockDefinitionId>, adHoc: Set<BuildingBlockDefinitionId>) {
        val caseProcess = mock<OperatonProcessDefinition>()
        whenever(caseProcess.id).thenReturn("case-process:1")
        whenever(operatonProcessService.getDeployedDefinitions(caseId)).thenReturn(listOf(caseProcess))
        givenProcessLinks("case-process:1", process)
        whenever(caseLinkRepository.findAllByCaseDefinitionId(caseId)).thenReturn(
            adHoc.map { CaseDefinitionBuildingBlockLink(caseDefinitionId = caseId, buildingBlockDefinitionId = it) }
        )
    }

    private fun givenNested(parent: BuildingBlockDefinitionId, child: BuildingBlockDefinitionId) {
        val processDefinitionId = "${parent.key}-process:1"
        whenever(processBuildingBlockRepository.findAllByIdBuildingBlockDefinitionId(parent)).thenReturn(
            listOf(
                ProcessDefinitionBuildingBlockDefinition(
                    ProcessDefinitionBuildingBlockDefinitionId(ProcessDefinitionId.of(processDefinitionId), parent),
                    true
                )
            )
        )
        givenProcessLinks(processDefinitionId, setOf(child))
    }

    private fun givenProcessLinks(processDefinitionId: String, ids: Set<BuildingBlockDefinitionId>) {
        val links = ids.map { id ->
            mock<BuildingBlockProcessLink>().also {
                whenever(it.processLinkType).thenReturn(BuildingBlockProcessLink.PROCESS_LINK_TYPE)
                whenever(it.buildingBlockDefinitionId).thenReturn(id)
            }
        }
        doReturn(links).whenever(processLinkService).getProcessLinks(processDefinitionId)
    }

    private fun givenDefinitions(vararg definitions: Pair<BuildingBlockDefinitionId, Boolean>) {
        definitions.forEach { (id, final) ->
            whenever(definitionRepository.findById(id))
                .thenReturn(Optional.of(BuildingBlockDefinition(id = id, name = id.key, final = final)))
        }
    }
}
