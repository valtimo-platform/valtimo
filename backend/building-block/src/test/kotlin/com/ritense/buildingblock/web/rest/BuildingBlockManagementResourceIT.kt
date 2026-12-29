/*
 * Copyright 2015-2025 Ritense BV, the Netherlands.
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

import tools.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.buildingblock.BaseIntegrationTest
import com.ritense.buildingblock.domain.CaseDefinitionBuildingBlockLink
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinition
import jakarta.persistence.EntityManager
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.buildingblock.domain.ProcessDefinitionBuildingBlockDefinitionId
import com.ritense.buildingblock.domain.definition.BuildingBlockDefinition
import com.ritense.buildingblock.domain.definition.BuildingBlockDefinitionArtwork
import com.ritense.buildingblock.domain.instance.BuildingBlockInstance
import com.ritense.buildingblock.domain.migration.AddBuildingBlockConfiguration
import com.ritense.buildingblock.domain.migration.AddBuildingBlockInstruction
import com.ritense.buildingblock.domain.migration.RemoveBuildingBlockConfiguration
import com.ritense.buildingblock.domain.migration.RemoveBuildingBlockInstruction
import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.repository.AddBuildingBlockConfigurationRepository
import com.ritense.buildingblock.repository.BuildingBlockDefinitionArtworkRepository
import com.ritense.buildingblock.repository.BuildingBlockInstanceRepository
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.buildingblock.repository.RemoveBuildingBlockConfigurationRepository
import com.ritense.buildingblock.web.rest.dto.BuildingBlockDefinitionDto
import com.ritense.case.domain.StartableItem
import com.ritense.case.domain.StartableItemId
import com.ritense.case.repository.StartableItemRepository
import com.ritense.case.web.rest.dto.StartableItemType
import com.ritense.case_.domain.definition.CaseDefinition
import com.ritense.case_.repository.CaseDefinitionRepository
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinition
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.document.service.DocumentService
import com.ritense.form.domain.FormDefinitionBlueprintId
import com.ritense.form.domain.FormIoFormDefinition
import com.ritense.form.domain.FormProcessLink
import com.ritense.form.repository.FormDefinitionRepository
import com.ritense.processdocument.domain.ProcessDefinitionCaseDefinition
import com.ritense.processdocument.domain.ProcessDefinitionCaseDefinitionId
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.processdocument.repository.ProcessDefinitionCaseDefinitionRepository
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.repository.ProcessLinkRepository
import com.ritense.valtimo.contract.blueprint.migration.BlueprintMigrationId
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionChecker
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.RuntimeService
import org.semver4j.Semver
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.http.MediaType
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.Optional
import java.util.UUID

class BuildingBlockManagementResourceIT @Autowired constructor(
    private val mockMvc: MockMvc,
    private val objectMapper: ObjectMapper,
    private val artworkRepository: BuildingBlockDefinitionArtworkRepository,
    private val caseDefinitionBuildingBlockLinkRepository: CaseDefinitionBuildingBlockLinkRepository,
    private val startableItemRepository: StartableItemRepository,
    private val processLinkRepository: ProcessLinkRepository,
    private val buildingBlockInstanceRepository: BuildingBlockInstanceRepository,
    private val documentService: DocumentService,
    private val processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val repositoryService: RepositoryService,
    private val runtimeService: RuntimeService,
    private val formDefinitionRepository: FormDefinitionRepository,
    private val addBuildingBlockConfigurationRepository: AddBuildingBlockConfigurationRepository,
    private val removeBuildingBlockConfigurationRepository: RemoveBuildingBlockConfigurationRepository,
    private val caseDefinitionRepository: CaseDefinitionRepository,
    private val entityManager: EntityManager,
) : BaseIntegrationTest() {

    @MockitoSpyBean
    lateinit var buildingBlockDefinitionChecker: BuildingBlockDefinitionChecker

    private val base = "/api/management/v1/building-block"
    private val key = "my-bb"
    private val version = "2.0.0"

    private lateinit var dto: BuildingBlockDefinitionDto

    @BeforeEach
    fun setup() {
        dto = BuildingBlockDefinitionDto(
            key = key,
            versionTag = version,
            name = "My Building Block",
            description = "desc",
            createdBy = "tester@ritense.com",
            createdDate = LocalDateTime.now(),
            basedOnVersionTag = null,
            final = false
        )
        doReturn("process-id")
            .whenever(buildingBlockProcessService)
            .createEmptyProcessAndLink(any(), any(), any())
        doReturn(mock<JsonSchemaDocumentDefinition>())
            .whenever(buildingBlockDocumentDefinitionService)
            .ensureEmptyFor(any(), any())
    }

    @Test
    @WithMockUser
    fun `should return 404 when list is empty`() {
        doReturn(emptyList<BuildingBlockDefinition>())
            .whenever(buildingBlockDefinitionRepository)
            .findAll()

        mockMvc.get(base)
            .andExpect { status { isNotFound() } }
    }

    @Test
    @WithMockUser
    fun `should return list when elements exist`() {
        val def = BuildingBlockDefinition(
            id = BuildingBlockDefinitionId(key, Semver.parse(version)!!),
            name = "My Building Block",
            description = "desc",
            createdBy = "tester@ritense.com",
            createdDate = LocalDateTime.now(),
            basedOnVersionTag = null,
            final = false
        )
        doReturn(listOf(def))
            .whenever(buildingBlockDefinitionRepository)
            .findAll()

        mockMvc.get(base)
            .andExpect {
                status { isOk() }
                jsonPath("\$[0].key") { value(key) }
                jsonPath("\$[0].versionTag") { value(version) }
                jsonPath("\$[0].name") { value("My Building Block") }
            }
    }

    /*
       The search, ordering and paging themselves are exercised against a real database in
       BuildingBlockManagementServiceSearchIT. These stub the service so they assert the HTTP
       contract - status and JSON shape - without depending on how the query is built.
     */
    @Test
    @WithMockUser
    fun `should return a page when searching`() {
        val alpha = dto.copy(key = "alpha", name = "Alpha")
        val charlie = dto.copy(key = "charlie", name = "Charlie")
        doReturn(PageImpl(listOf(alpha, charlie), PageRequest.of(0, 10), 2))
            .whenever(buildingBlockManagementService)
            .searchLatestPerKey(anyOrNull(), any())

        mockMvc.get("$base/search")
            .andExpect {
                status { isOk() }
                jsonPath("$.totalElements") { value(2) }
                jsonPath("$.content[0].name") { value("Alpha") }
                jsonPath("$.content[1].name") { value("Charlie") }
            }
    }

    @Test
    @WithMockUser
    fun `should pass the search term and pageable through to the service`() {
        doReturn(PageImpl(emptyList<BuildingBlockDefinitionDto>(), PageRequest.of(1, 5), 0))
            .whenever(buildingBlockManagementService)
            .searchLatestPerKey(anyOrNull(), any())

        mockMvc.get("$base/search") {
            param("searchTerm", "invoice")
            param("page", "1")
            param("size", "5")
        }.andExpect { status { isOk() } }

        val pageable = argumentCaptor<Pageable>()
        verify(buildingBlockManagementService).searchLatestPerKey(eq("invoice"), pageable.capture())
        assertEquals(1, pageable.firstValue.pageNumber)
        assertEquals(5, pageable.firstValue.pageSize)
        assertEquals(Sort.by(Sort.Order.asc("name")), pageable.firstValue.sort)
    }

    @Test
    @WithMockUser
    fun `should return 400 when sorting the search on the version tag`() {
        mockMvc.get("$base/search") {
            param("sort", "versionTag,DESC")
        }.andExpect {
            status { isBadRequest() }
        }
    }

    @Test
    @WithMockUser
    fun `should return an empty page rather than 404 when nothing matches`() {
        doReturn(PageImpl(emptyList<BuildingBlockDefinitionDto>(), PageRequest.of(0, 10), 0))
            .whenever(buildingBlockManagementService)
            .searchLatestPerKey(anyOrNull(), any())

        mockMvc.get("$base/search")
            .andExpect {
                status { isOk() }
                jsonPath("$.totalElements") { value(0) }
                jsonPath("$.content") { isEmpty() }
            }
    }

    @Test
    @WithMockUser
    fun `should create definition and return 200 with body`() {
        val body = mapOf(
            "key" to key,
            "versionTag" to version,
            "name" to "My Building Block",
            "description" to "desc"
        )
        val saved = BuildingBlockDefinition(
            id = BuildingBlockDefinitionId(key, Semver.parse(version)!!),
            name = "My Building Block",
            description = "desc",
            createdBy = "tester@ritense.com",
            createdDate = LocalDateTime.now(),
            basedOnVersionTag = null,
            final = false
        )
        doReturn(saved)
            .whenever(buildingBlockDefinitionRepository)
            .saveAndFlush(any())

        mockMvc.post(base) {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsBytes(body)
        }.andExpect {
            status { isOk() }
            jsonPath("$.key") { value(key) }
            jsonPath("$.versionTag") { value(version) }
            jsonPath("$.name") { value("My Building Block") }
        }
    }

    @Test
    @WithMockUser
    fun `should return 200 when definition exists`() {
        val entity = BuildingBlockDefinition(
            id = BuildingBlockDefinitionId(key, Semver.parse(version)!!),
            name = "My Building Block",
            description = "desc",
            createdBy = "tester@ritense.com",
            createdDate = LocalDateTime.now(),
            basedOnVersionTag = null,
            final = false
        )
        doReturn(Optional.of(entity))
            .whenever(buildingBlockDefinitionRepository)
            .findById(eq(entity.id))

        mockMvc.get("$base/{k}/version/{v}", key, version)
            .andExpect {
                status { isOk() }
                jsonPath("$.key") { value(key) }
                jsonPath("$.versionTag") { value(version) }
                jsonPath("$.name") { value("My Building Block") }
            }
    }

    @Test
    @WithMockUser
    fun `should return 404 when definition not found`() {
        val id = BuildingBlockDefinitionId(key, Semver.parse(version)!!)
        doReturn(Optional.empty<BuildingBlockDefinition>())
            .whenever(buildingBlockDefinitionRepository)
            .findById(eq(id))

        mockMvc.get("$base/{k}/version/{v}", key, version)
            .andExpect { status { isNotFound() } }
    }

    @Test
    @WithMockUser
    fun `should update and return 200 with updated body`() {
        val body = mapOf("name" to "Updated name", "description" to "Updated desc")
        val existing = BuildingBlockDefinition(
            id = BuildingBlockDefinitionId(key, Semver.parse(version)!!),
            name = "My Building Block",
            description = "desc",
            createdBy = "tester@ritense.com",
            createdDate = LocalDateTime.now(),
            basedOnVersionTag = null,
            final = false
        )
        val updated = BuildingBlockDefinition(
            id = existing.id,
            name = "Updated name",
            description = "Updated desc",
            createdBy = existing.createdBy,
            createdDate = existing.createdDate,
            basedOnVersionTag = existing.basedOnVersionTag,
            final = existing.final
        )
        doReturn(Optional.of(existing))
            .whenever(buildingBlockDefinitionRepository)
            .findById(eq(existing.id))
        doReturn(updated)
            .whenever(buildingBlockDefinitionRepository)
            .save(any())

        mockMvc.put("$base/{k}/version/{v}", key, version) {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsBytes(body)
        }.andExpect {
            status { isOk() }
            jsonPath("$.name") { value("Updated name") }
            jsonPath("$.description") { value("Updated desc") }
        }
    }

    @Test
    @WithMockUser
    fun `should return 404 when update target not found`() {
        val id = BuildingBlockDefinitionId(key, Semver.parse(version)!!)
        doReturn(Optional.empty<BuildingBlockDefinition>())
            .whenever(buildingBlockDefinitionRepository)
            .findById(eq(id))

        mockMvc.put("$base/{k}/version/{v}", key, version) {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsBytes(mapOf("name" to "irrelevant"))
        }.andExpect { status { isNotFound() } }
    }

    @Test
    @WithMockUser
    fun `should create empty document definition on creation`() {
        val body = mapOf(
            "key" to key,
            "versionTag" to version,
            "name" to "My Building Block",
            "description" to "desc"
        )
        val saved = BuildingBlockDefinition(
            id = BuildingBlockDefinitionId(key, Semver.parse(version)!!),
            name = "My Building Block",
            description = "desc",
            createdBy = null,
            createdDate = null,
            basedOnVersionTag = null,
            final = false
        )
        doReturn(saved)
            .whenever(buildingBlockDefinitionRepository)
            .saveAndFlush(any())

        mockMvc.post(base) {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsBytes(body)
        }.andExpect { status { isOk() } }

        verify(buildingBlockDocumentDefinitionService).ensureEmptyFor(eq(key), eq(version))
    }

    @Test
    @WithMockUser
    fun `should create empty process definition marked as main on creation`() {
        val body = mapOf(
            "key" to key,
            "versionTag" to version,
            "name" to "My Building Block",
            "description" to "desc"
        )
        val saved = BuildingBlockDefinition(
            id = BuildingBlockDefinitionId(key, Semver.parse(version)!!),
            name = "My Building Block",
            description = "desc",
            createdBy = null,
            createdDate = null,
            basedOnVersionTag = null,
            final = false
        )
        doReturn(saved)
            .whenever(buildingBlockDefinitionRepository)
            .saveAndFlush(any())

        mockMvc.post(base) {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsBytes(body)
        }.andExpect { status { isOk() } }

        verify(buildingBlockProcessService).createEmptyProcessAndLink(eq("My Building Block"), eq(key), eq(version))
    }

    @Test
    @WithMockUser
    fun `should create draft version`() {
        val newVersion = "2.1.0"
        val draftDto = dto.copy(versionTag = newVersion, basedOnVersionTag = version, final = false)
        doReturn(draftDto).whenever(buildingBlockManagementService).createDraft(key, version, newVersion)

        mockMvc.post("$base/{key}/version/{version}/draft", key, version) {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsBytes(mapOf("versionTag" to newVersion))
        }.andExpect {
            status { isOk() }
            jsonPath("$.versionTag") { value(newVersion) }
            jsonPath("$.basedOnVersionTag") { value(version) }
            jsonPath("$.final") { value(false) }
        }

        verify(buildingBlockManagementService).createDraft(key, version, newVersion)
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should delete a draft version together with its artwork`() {
        val id = saveDefinition(final = false, withArtwork = true)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
        assertThat(artworkRepository.existsById(id)).isFalse()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should delete a final version`() {
        val id = saveDefinition(final = true)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should return 404 when deleting an unknown version`() {
        mockMvc.delete("$base/{k}/version/{v}", "does-not-exist", "1.0.0")
            .andExpect { status { isNotFound() } }
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version linked to a case definition`() {
        val id = saveDefinition()
        caseDefinitionBuildingBlockLinkRepository.saveAndFlush(
            CaseDefinitionBuildingBlockLink(caseDefinitionId = CASE_DEFINITION_ID, buildingBlockDefinitionId = id)
        )

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.detail") {
                    value(
                        "This building block is used by: case definition 'bb-case' version 1.0.0. " +
                            "Remove these references before deleting."
                    )
                }
                jsonPath("$.buildingBlockDefinitionId") { value(id.toString()) }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("CASE_LINK") }
                jsonPath("$.references[0].caseDefinitionKey") { value("bb-case") }
                jsonPath("$.references[0].versionTag") { value("1.0.0") }
            }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version that is a startable item of a case`() {
        val id = saveDefinition()
        startableItemRepository.saveAndFlush(
            StartableItem(
                StartableItemId(CASE_DEFINITION_ID, id.key, StartableItemType.BUILDING_BLOCK, id.versionTag.toString()),
                sortOrder = 0
            )
        )

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("STARTABLE_ITEM") }
                jsonPath("$.references[0].caseDefinitionKey") { value("bb-case") }
            }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version that a process without a known owner calls`() {
        val id = saveDefinition()
        val callerProcessDefinitionId = deployProcess(name = null)
        saveProcessLink(id, callerProcessDefinitionId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("PROCESS_LINK") }
                jsonPath("$.references[0].processDefinitionId") { value(callerProcessDefinitionId) }
                jsonPath("$.references[0].activityId") { value("callActivity") }
                jsonPath("$.references[0].ownerType") { doesNotExist() }
                jsonPath("$.references[0].processDefinitionName") { doesNotExist() }
            }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should name the case definition that owns the calling process`() {
        val id = saveDefinition()
        val callerProcessDefinitionId = deployProcess(name = null)
        processDefinitionCaseDefinitionRepository.saveAndFlush(
            ProcessDefinitionCaseDefinition(
                ProcessDefinitionCaseDefinitionId(ProcessDefinitionId.of(callerProcessDefinitionId), CASE_DEFINITION_ID)
            )
        )
        saveProcessLink(id, callerProcessDefinitionId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references[0].type") { value("PROCESS_LINK") }
                jsonPath("$.references[0].ownerType") { value("CASE_DEFINITION") }
                jsonPath("$.references[0].ownerKey") { value("bb-case") }
                jsonPath("$.references[0].ownerVersionTag") { value("1.0.0") }
                jsonPath("$.detail") {
                    value(
                        "This building block is used by: process link in process '${processKeyOf(callerProcessDefinitionId)}' " +
                            "of case definition 'bb-case' version 1.0.0 (activity 'callActivity'). " +
                            "Remove these references before deleting."
                    )
                }
            }
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should name the building block that owns the calling process`() {
        val id = saveDefinition()
        val callerId = saveDefinition()
        val callerProcessDefinitionId = deployProcess()
        val callerProcessKey = processKeyOf(callerProcessDefinitionId)
        processDefinitionBuildingBlockDefinitionRepository.saveAndFlush(
            ProcessDefinitionBuildingBlockDefinition(
                ProcessDefinitionBuildingBlockDefinitionId(ProcessDefinitionId.of(callerProcessDefinitionId), callerId)
            )
        )
        saveProcessLink(id, callerProcessDefinitionId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references[0].type") { value("PROCESS_LINK") }
                jsonPath("$.references[0].processDefinitionKey") { value(callerProcessKey) }
                jsonPath("$.references[0].processDefinitionName") { value("Caller process") }
                jsonPath("$.references[0].ownerType") { value("BUILDING_BLOCK") }
                jsonPath("$.references[0].ownerKey") { value(callerId.key) }
                jsonPath("$.references[0].ownerVersionTag") { value("1.0.0") }
            }
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should delete a version that only a superseded case process without running cases calls`() {
        val id = saveDefinition()
        saveProcessLink(id, deployProcess(versionTag = "DETACHED:$CASE_DEFINITION_ID"))

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version that a superseded case process with a running case calls`() {
        val id = saveDefinition()
        val callerProcessDefinitionId = deployProcess(versionTag = "DETACHED:$CASE_DEFINITION_ID")
        saveProcessLink(id, callerProcessDefinitionId)
        runtimeService.startProcessInstanceById(callerProcessDefinitionId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("PROCESS_LINK") }
                jsonPath("$.references[0].processDefinitionId") { value(callerProcessDefinitionId) }
            }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should delete a version whose calling process is no longer in Operaton`() {
        val id = saveDefinition()
        saveProcessLink(id, "caller:1:${UUID.randomUUID()}")

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version whose form a case process uses`() {
        val id = saveDefinition()
        val formId = createForm(id, "intake-form")
        val callerProcessDefinitionId = deployProcess()
        processDefinitionCaseDefinitionRepository.saveAndFlush(
            ProcessDefinitionCaseDefinition(
                ProcessDefinitionCaseDefinitionId(ProcessDefinitionId.of(callerProcessDefinitionId), CASE_DEFINITION_ID)
            )
        )
        saveFormProcessLink(callerProcessDefinitionId, formId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("FORM_PROCESS_LINK") }
                jsonPath("$.references[0].formName") { value("intake-form") }
                jsonPath("$.references[0].processDefinitionId") { value(callerProcessDefinitionId) }
                jsonPath("$.references[0].processDefinitionKey") { value(processKeyOf(callerProcessDefinitionId)) }
                jsonPath("$.references[0].processDefinitionName") { value("Caller process") }
                jsonPath("$.references[0].activityId") { value("userTask") }
            }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should delete a version whose own process uses its own form`() {
        val id = saveDefinition()
        val formId = createForm(id, "own-form")
        val ownProcessDefinitionId = deployProcess()
        processDefinitionBuildingBlockDefinitionRepository.saveAndFlush(
            ProcessDefinitionBuildingBlockDefinition(
                ProcessDefinitionBuildingBlockDefinitionId(ProcessDefinitionId.of(ownProcessDefinitionId), id)
            )
        )
        saveFormProcessLink(ownProcessDefinitionId, formId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should delete a version whose superseded own process uses its own form`() {
        val id = saveDefinition()
        val formId = createForm(id, "own-form")
        saveFormProcessLink(deployProcess(versionTag = "DETACHED:BB:$id"), formId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should delete a version whose old unprefixed superseded own process uses its own form`() {
        val id = saveDefinition()
        val formId = createForm(id, "own-form")
        saveFormProcessLink(deployProcess(versionTag = "DETACHED:$id"), formId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version whose form a running old unprefixed process of a case with the same key uses`() {
        val id = saveDefinition()
        caseDefinitionRepository.saveAndFlush(
            CaseDefinition(
                id = CaseDefinitionId.of(id.key, "9.9.9"),
                name = id.key,
                createdDate = LocalDateTime.now()
            )
        )
        val formId = createForm(id, "shared-form")
        val oldCaseProcessDefinitionId = deployProcess(versionTag = "DETACHED:$id")
        saveFormProcessLink(oldCaseProcessDefinitionId, formId)
        runtimeService.startProcessInstanceById(oldCaseProcessDefinitionId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references[0].type") { value("FORM_PROCESS_LINK") }
            }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version that a case migration plan adds`() {
        val id = saveDefinition()
        addBuildingBlockConfigurationRepository.saveAndFlush(
            AddBuildingBlockConfiguration(
                CASE_MIGRATION_ID,
                listOf(AddBuildingBlockInstruction(id.key, id.versionTag.toString()))
            )
        )

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("MIGRATION_PLAN") }
                jsonPath("$.references[0].ownerType") { value("CASE_DEFINITION") }
                jsonPath("$.references[0].ownerKey") { value("bb-case") }
                jsonPath("$.references[0].ownerVersionTag") { value("1.0.0") }
                jsonPath("$.references[0].migrationKey") { value("to-new-block") }
            }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version that a case migration plan removes`() {
        val id = saveDefinition()
        removeBuildingBlockConfigurationRepository.saveAndFlush(
            RemoveBuildingBlockConfiguration(
                CASE_MIGRATION_ID,
                listOf(RemoveBuildingBlockInstruction(id.key, id.versionTag.toString()))
            )
        )

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("MIGRATION_PLAN") }
                jsonPath("$.references[0].migrationKey") { value("to-new-block") }
            }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should delete a version that a case migration plan removes without naming a version`() {
        val id = saveDefinition()
        removeBuildingBlockConfigurationRepository.saveAndFlush(
            RemoveBuildingBlockConfiguration(CASE_MIGRATION_ID, listOf(RemoveBuildingBlockInstruction(id.key)))
        )

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version with running instances`() {
        val id = saveDefinition()
        val processDefinitionId = deployProcess()
        processDefinitionBuildingBlockDefinitionRepository.saveAndFlush(
            ProcessDefinitionBuildingBlockDefinition(
                ProcessDefinitionBuildingBlockDefinitionId(ProcessDefinitionId.of(processDefinitionId), id),
                main = true
            )
        )
        repeat(2) { runtimeService.startProcessInstanceById(processDefinitionId) }

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("INSTANCE") }
                jsonPath("$.references[0].count") { value(2) }
            }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete a version while an old unprefixed process it claims still runs`() {
        val id = saveDefinition()
        val processDefinitionId = deployProcess(versionTag = "DETACHED:$id")
        runtimeService.startProcessInstanceById(processDefinitionId)

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect {
                status { isConflict() }
                jsonPath("$.references.length()") { value(1) }
                jsonPath("$.references[0].type") { value("INSTANCE") }
                jsonPath("$.references[0].count") { value(1) }
            }

        assertThat(repositoryService.getProcessDefinition(processDefinitionId)).isNotNull()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should delete the finished instances of a version with their documents and nested instances`() {
        val id = saveDefinition()
        val otherId = saveDefinition()
        val definition = buildingBlockDefinitionRepository.findById(id).orElseThrow()
        val otherDefinition = buildingBlockDefinitionRepository.findById(otherId).orElseThrow()
        val parent = buildingBlockInstanceRepository.saveAndFlush(
            BuildingBlockInstance(documentId = createDocument(), definition = definition)
        )
        val sibling = buildingBlockInstanceRepository.saveAndFlush(
            BuildingBlockInstance(documentId = createDocument(), definition = definition)
        )
        val nested = buildingBlockInstanceRepository.saveAndFlush(
            BuildingBlockInstance(
                documentId = createDocument(),
                definition = otherDefinition,
                parentBuildingBlockInstanceId = parent.id
            )
        )
        entityManager.clear()

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }
        entityManager.flush()
        entityManager.clear()

        assertThat(listOf(parent, sibling, nested)).allSatisfy { instance ->
            assertThat(buildingBlockInstanceRepository.existsById(instance.id)).isFalse()
            assertThat(runWithoutAuthorization { documentService.findBy(JsonSchemaDocumentId.existingId(instance.documentId)) })
                .isEmpty()
        }
        assertThat(buildingBlockDefinitionRepository.existsById(otherId)).isTrue()
    }

    @Test
    @WithMockUser
    @Transactional
    fun `should refuse to delete outside a draft environment`() {
        val id = saveDefinition()
        doReturn(false).whenever(buildingBlockDefinitionChecker).canUpdateGlobalConfiguration()

        mockMvc.delete("$base/{k}/version/{v}", id.key, id.versionTag.toString())
            .andExpect { status { isForbidden() } }

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    private fun saveProcessLink(id: BuildingBlockDefinitionId, callerProcessDefinitionId: String) {
        processLinkRepository.saveAndFlush(
            BuildingBlockProcessLink(
                id = UUID.randomUUID(),
                processDefinitionId = callerProcessDefinitionId,
                activityId = "callActivity",
                activityType = ActivityTypeWithEventName.CALL_ACTIVITY_START,
                buildingBlockDefinitionId = id,
                pluginConfigurationMappings = emptyMap(),
            )
        )
    }

    private fun saveFormProcessLink(processDefinitionId: String, formId: UUID) {
        processLinkRepository.saveAndFlush(
            FormProcessLink(
                id = UUID.randomUUID(),
                processDefinitionId = processDefinitionId,
                activityId = "userTask",
                activityType = ActivityTypeWithEventName.USER_TASK_CREATE,
                formDefinitionId = formId,
            )
        )
    }

    private fun createForm(id: BuildingBlockDefinitionId, name: String): UUID = requireNotNull(
        formDefinitionRepository.saveAndFlush(
            FormIoFormDefinition(UUID.randomUUID(), name, "{}", FormDefinitionBlueprintId.forBuildingBlock(id), false)
        ).id
    )

    private fun deployProcess(name: String? = "Caller process", versionTag: String? = null): String {
        val processKey = "caller-process-${UUID.randomUUID().toString().take(8)}"
        val deployment = repositoryService.createDeployment()
            .addString("$processKey.bpmn", bpmn(processKey, name, versionTag))
            .deploy()
        return repositoryService.createProcessDefinitionQuery()
            .deploymentId(deployment.id)
            .singleResult()!!
            .id
    }

    private fun processKeyOf(processDefinitionId: String) =
        repositoryService.getProcessDefinition(processDefinitionId).key

    private fun bpmn(processKey: String, name: String?, versionTag: String?) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                     xmlns:operaton="http://operaton.org/schema/1.0/bpmn"
                     targetNamespace="http://valtimo.nl/test">
          <process id="$processKey" ${name?.let { "name=\"$it\"" } ?: ""} isExecutable="true"
                   ${versionTag?.let { "operaton:versionTag=\"$it\"" } ?: ""} operaton:historyTimeToLive="1">
            <startEvent id="start" />
            <sequenceFlow id="toWait" sourceRef="start" targetRef="wait" />
            <receiveTask id="wait" />
          </process>
        </definitions>
    """.trimIndent()

    private fun saveDefinition(final: Boolean = false, withArtwork: Boolean = false): BuildingBlockDefinitionId {
        val id = BuildingBlockDefinitionId.of("delete-${UUID.randomUUID().toString().take(8)}", "1.0.0")
        val definition = BuildingBlockDefinition(
            id = id,
            name = "Delete block",
            description = "description",
            createdBy = "tester",
            createdDate = LocalDateTime.now(),
            basedOnVersionTag = null,
            final = final
        )
        if (withArtwork) {
            definition.artwork = BuildingBlockDefinitionArtwork(id = id, definition = definition, imageBase64 = "aW1hZ2U=")
        }
        buildingBlockDefinitionRepository.saveAndFlush(definition)
        return id
    }

    private fun createDocument(): UUID = runWithoutAuthorization {
        documentService.createDocument(
            NewDocumentRequest(
                CASE_DEFINITION_ID.key,
                CASE_DEFINITION_ID.key,
                CASE_DEFINITION_ID.versionTag.toString(),
                objectMapper.createObjectNode()
            )
        ).resultingDocument().orElseThrow().id().getId()
    }

    companion object {
        private val CASE_DEFINITION_ID = CaseDefinitionId.of("bb-case", "1.0.0")
        private val CASE_MIGRATION_ID = BlueprintMigrationId.from(CASE_DEFINITION_ID, "to-new-block")
    }
}
