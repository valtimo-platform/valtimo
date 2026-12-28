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

package com.ritense.case.service

import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.request.AuthorizationRequest
import com.ritense.case_.domain.definition.CaseDefinition
import com.ritense.case.domain.group.CaseDefinitionGroup
import com.ritense.case.domain.group.CaseDefinitionGroupMember
import com.ritense.case.domain.group.CaseDefinitionGroupMemberId
import com.ritense.case.domain.group.GroupListColumn
import com.ritense.case.domain.group.GroupListColumnId
import com.ritense.case.domain.group.GroupListColumnPathMapping
import com.ritense.case.domain.group.GroupListColumnPathMappingId
import com.ritense.case.domain.group.GroupQuickSearch
import com.ritense.case.domain.ColumnDefaultSort
import com.ritense.case.exception.CaseDefinitionGroupAccessDeniedException
import com.ritense.case.exception.CaseDefinitionGroupNotFoundException
import com.ritense.case.repository.CaseDefinitionGroupMemberRepository
import com.ritense.case.repository.CaseDefinitionGroupRepository
import com.ritense.case.repository.GroupListColumnPathMappingRepository
import com.ritense.case.repository.GroupHiddenListColumnRepository
import com.ritense.case.repository.GroupListColumnRepository
import com.ritense.case.repository.GroupQuickSearchRepository
import com.ritense.case.repository.GroupSearchFieldPathMappingRepository
import com.ritense.case.repository.GroupSearchFieldRepository
import com.ritense.case.web.rest.dto.CaseDefinitionQuickSearchDto
import com.ritense.document.domain.InternalCaseStatus
import com.ritense.document.domain.InternalCaseStatusColor
import com.ritense.document.domain.InternalCaseStatusId
import com.ritense.document.domain.search.SearchWithConfigRequest
import com.ritense.document.service.DocumentSearchService
import com.ritense.document.service.InternalCaseStatusService
import com.ritense.search.domain.DisplayType
import com.ritense.search.domain.EmptyDisplayTypeParameter
import com.ritense.valueresolver.IsolatedValueResolverService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.access.AccessDeniedException
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.domain.Pageable
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.SimpleTransactionStatus
import java.util.Optional
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupCaseInstanceServiceTest {

    lateinit var groupRepository: CaseDefinitionGroupRepository
    lateinit var memberRepository: CaseDefinitionGroupMemberRepository
    lateinit var listColumnRepository: GroupListColumnRepository
    lateinit var listColumnPathMappingRepository: GroupListColumnPathMappingRepository
    lateinit var searchFieldRepository: GroupSearchFieldRepository
    lateinit var searchFieldPathMappingRepository: GroupSearchFieldPathMappingRepository
    lateinit var quickSearchRepository: GroupQuickSearchRepository
    lateinit var documentSearchService: DocumentSearchService
    lateinit var isolatedValueResolver: IsolatedValueResolverService
    lateinit var authorizationService: AuthorizationService
    lateinit var caseDefinitionService: CaseDefinitionService
    lateinit var internalCaseStatusService: InternalCaseStatusService
    lateinit var hiddenListColumnRepository: GroupHiddenListColumnRepository
    lateinit var service: GroupCaseInstanceService

    @BeforeEach
    fun setUp() {
        groupRepository = mock()
        memberRepository = mock()
        listColumnRepository = mock()
        listColumnPathMappingRepository = mock()
        searchFieldRepository = mock()
        searchFieldPathMappingRepository = mock()
        quickSearchRepository = mock()
        documentSearchService = mock()
        isolatedValueResolver = mock()
        authorizationService = mock()
        caseDefinitionService = mock()
        internalCaseStatusService = mock()
        hiddenListColumnRepository = mock()
        whenever(groupRepository.existsById(any<String>())).thenReturn(true)

        service = GroupCaseInstanceService(
            groupRepository,
            memberRepository,
            listColumnRepository,
            listColumnPathMappingRepository,
            searchFieldRepository,
            searchFieldPathMappingRepository,
            quickSearchRepository,
            documentSearchService,
            isolatedValueResolver,
            authorizationService,
            caseDefinitionService,
            internalCaseStatusService,
            hiddenListColumnRepository,
            mock<PlatformTransactionManager> {
                on { getTransaction(any()) } doReturn SimpleTransactionStatus()
            },
        )
    }

    @Test
    fun `should get group by key`() {
        val groupKey = "test_group"
        mockAccessibleGroup(groupKey)
        val group = createTestGroup(groupKey)

        whenever(groupRepository.findById(groupKey)).thenReturn(Optional.of(group))

        val result = service.getGroup(groupKey)

        assertEquals(groupKey, result.key)
        assertEquals("Test Group", result.title)
    }

    @Test
    fun `should return empty list when no accessible groups`() {
        whenever(groupRepository.findAllByOrderByOrderAsc()).thenReturn(emptyList())

        val result = service.getAccessibleGroups()

        assertTrue(result.isEmpty())
    }

    @Test
    fun `should get list columns for group`() {
        val groupKey = "test_group"
        mockAccessibleGroup(groupKey)
        val group = createTestGroup(groupKey)
        val column = GroupListColumn(
            id = GroupListColumnId(groupKey = groupKey, columnKey = "name"),
            group = group,
            title = "Name",
            displayType = DisplayType("string", EmptyDisplayTypeParameter()),
            sortable = true,
            defaultSort = null,
            order = 0,
            exportable = true
        )

        whenever(listColumnRepository.findByIdGroupKeyOrderByOrderAsc(groupKey)).thenReturn(listOf(column))

        val result = service.getListColumns(groupKey)

        assertEquals(1, result.size)
        assertEquals("name", result[0].key)
    }

    @Test
    fun `should get internal case statuses for group members`() {
        val groupKey = "test_group"
        val statuses = listOf(
            InternalCaseStatus(
                id = InternalCaseStatusId("test-case", "open"),
                title = "Open",
                visibleInCaseListByDefault = true,
                order = 0,
                retentionPeriodInDays = -1,
                color = InternalCaseStatusColor.GRAY
            ),
            InternalCaseStatus(
                id = InternalCaseStatusId("test-case", "closed"),
                title = "Closed",
                visibleInCaseListByDefault = false,
                order = 1,
                retentionPeriodInDays = -1,
                color = InternalCaseStatusColor.GRAY
            )
        )

        mockAccessibleGroup(groupKey)
        whenever(internalCaseStatusService.getInternalCaseStatusesByKeys(listOf("test-case"))).thenReturn(statuses)

        val result = service.getInternalCaseStatuses(groupKey)

        assertEquals(2, result.size)
        assertEquals("open", result[0].id.key)
        assertEquals("closed", result[1].id.key)
    }

    @Test
    fun `should return each status key once when members share a status`() {
        val groupKey = "test_group"
        val statuses = listOf(
            InternalCaseStatus(
                id = InternalCaseStatusId("case-a", "open"),
                title = "Open A",
                visibleInCaseListByDefault = true,
                order = 0,
                retentionPeriodInDays = -1,
                color = InternalCaseStatusColor.GRAY
            ),
            InternalCaseStatus(
                id = InternalCaseStatusId("case-b", "open"),
                title = "Open B",
                visibleInCaseListByDefault = true,
                order = 0,
                retentionPeriodInDays = -1,
                color = InternalCaseStatusColor.BLUE
            ),
            InternalCaseStatus(
                id = InternalCaseStatusId("case-b", "closed"),
                title = "Closed",
                visibleInCaseListByDefault = false,
                order = 1,
                retentionPeriodInDays = -1,
                color = InternalCaseStatusColor.GRAY
            )
        )

        mockAccessibleGroup(groupKey)
        whenever(internalCaseStatusService.getInternalCaseStatusesByKeys(listOf("test-case"))).thenReturn(statuses)

        val result = service.getInternalCaseStatuses(groupKey)

        assertEquals(listOf("open", "closed"), result.map { it.id.key })
        assertEquals("Open A", result[0].title)
    }

    @Test
    fun `should deny internal statuses when no accessible members`() {
        val groupKey = "test_group"

        whenever(memberRepository.findByIdGroupKeyOrderByOrderAsc(groupKey)).thenReturn(emptyList())

        assertThrows<CaseDefinitionGroupAccessDeniedException> {
            service.getInternalCaseStatuses(groupKey)
        }
    }

    @Test
    fun `should throw not found for unknown group`() {
        whenever(groupRepository.existsById("unknown")).thenReturn(false)

        assertThrows<CaseDefinitionGroupNotFoundException> { service.getGroup("unknown") }
        assertThrows<CaseDefinitionGroupNotFoundException> { service.getListColumns("unknown") }
        assertThrows<CaseDefinitionGroupNotFoundException> { service.getSearchFields("unknown") }
        assertThrows<CaseDefinitionGroupNotFoundException> { service.requireAccessibleMembers("unknown") }
        assertThrows<CaseDefinitionGroupNotFoundException> {
            service.search("unknown", SearchWithConfigRequest(), Pageable.ofSize(10))
        }
    }

    @Test
    fun `should deny group details when no accessible members`() {
        val groupKey = "test_group"
        whenever(memberRepository.findByIdGroupKeyOrderByOrderAsc(groupKey)).thenReturn(emptyList())

        assertThrows<CaseDefinitionGroupAccessDeniedException> { service.getGroup(groupKey) }
        assertThrows<CaseDefinitionGroupAccessDeniedException> { service.getListColumns(groupKey) }
        assertThrows<CaseDefinitionGroupAccessDeniedException> { service.getSearchFields(groupKey) }
    }

    @Test
    fun `should return accessible member count with group`() {
        val groupKey = "test_group"
        val group = createTestGroup(groupKey)
        mockAccessibleGroup(groupKey)
        whenever(groupRepository.findById(groupKey)).thenReturn(Optional.of(group))

        val result = service.getAccessibleGroup(groupKey)

        assertEquals(1, result.memberCount)
        assertEquals(groupKey, result.group.key)
    }

    @Test
    fun `should deny search when no accessible members`() {
        val groupKey = "test_group"

        whenever(memberRepository.findByIdGroupKeyOrderByOrderAsc(groupKey)).thenReturn(emptyList())

        assertThrows<CaseDefinitionGroupAccessDeniedException> {
            service.search(groupKey, SearchWithConfigRequest(), Pageable.ofSize(10))
        }
    }

    @Test
    fun `should get quick search list for group and user`() {
        val groupKey = "test_group"
        val userId = "user123"
        val quickSearches = listOf(
            GroupQuickSearch(
                id = UUID.randomUUID(),
                queryPath = "?status=open",
                title = "Open Cases",
                groupKey = groupKey,
                userId = userId
            ),
            GroupQuickSearch(
                id = UUID.randomUUID(),
                queryPath = "?assignee=me",
                title = "My Cases",
                groupKey = groupKey,
                userId = userId
            )
        )

        mockAccessibleGroup(groupKey)
        whenever(quickSearchRepository.findAllByGroupKeyAndUserId(groupKey, userId)).thenReturn(quickSearches)

        val result = service.getQuickSearchList(groupKey, userId)

        assertEquals(2, result.size)
        assertEquals("Open Cases", result[0].title)
        assertEquals("My Cases", result[1].title)
    }

    @Test
    fun `should store new quick search`() {
        val groupKey = "test_group"
        val userId = "user123"
        val request = CaseDefinitionQuickSearchDto("?status=open", "Open Cases")

        mockAccessibleGroup(groupKey)
        whenever(quickSearchRepository.existsByGroupKeyAndUserIdAndTitle(groupKey, userId, request.title))
            .thenReturn(false)

        service.storeQuickSearch(groupKey, request, userId)

        verify(quickSearchRepository, times(1)).save(any())
    }

    @Test
    fun `should throw when storing duplicate quick search`() {
        val groupKey = "test_group"
        mockAccessibleGroup(groupKey)
        val userId = "user123"
        val request = CaseDefinitionQuickSearchDto("?status=open", "Open Cases")

        whenever(quickSearchRepository.existsByGroupKeyAndUserIdAndTitle(groupKey, userId, request.title))
            .thenReturn(true)

        assertThrows<IllegalArgumentException> {
            service.storeQuickSearch(groupKey, request, userId)
        }

        verify(quickSearchRepository, never()).save(any())
    }

    @Test
    fun `should delete existing quick search`() {
        val groupKey = "test_group"
        val userId = "user123"
        val title = "Open Cases"

        mockAccessibleGroup(groupKey)
        whenever(quickSearchRepository.existsByGroupKeyAndUserIdAndTitle(groupKey, userId, title))
            .thenReturn(true)

        service.deleteQuickSearch(groupKey, userId, title)

        verify(quickSearchRepository, times(1)).deleteByGroupKeyAndUserIdAndTitle(groupKey, userId, title)
    }

    @Test
    fun `should throw when deleting non-existing quick search`() {
        val groupKey = "test_group"
        mockAccessibleGroup(groupKey)
        val userId = "user123"
        val title = "Nonexistent"

        whenever(quickSearchRepository.existsByGroupKeyAndUserIdAndTitle(groupKey, userId, title))
            .thenReturn(false)

        assertThrows<IllegalArgumentException> {
            service.deleteQuickSearch(groupKey, userId, title)
        }

        verify(quickSearchRepository, never()).deleteByGroupKeyAndUserIdAndTitle(any(), any(), any())
    }

    @Test
    fun `hasViewPermission should return false when AccessDeniedException is thrown`() {
        val groupKey = "test_group"
        val group = createTestGroup(groupKey)
        val member = CaseDefinitionGroupMember(
            id = CaseDefinitionGroupMemberId(groupKey = groupKey, caseDefinitionKey = "test-case"),
            group = group,
            order = 0
        )
        val caseDefinition = mock<CaseDefinition>()

        whenever(memberRepository.findByIdGroupKeyOrderByOrderAsc(groupKey)).thenReturn(listOf(member))
        whenever(caseDefinitionService.getActiveCaseDefinition("test-case")).thenReturn(caseDefinition)
        whenever(authorizationService.hasPermission(any<AuthorizationRequest<CaseDefinition>>()))
            .thenThrow(AccessDeniedException("Access denied"))

        val result = service.getAccessibleMembers(groupKey)

        assertTrue(result.isEmpty())
    }

    @Test
    fun `hasViewPermission should propagate non-authorization exceptions`() {
        val groupKey = "test_group"
        val group = createTestGroup(groupKey)
        val member = CaseDefinitionGroupMember(
            id = CaseDefinitionGroupMemberId(groupKey = groupKey, caseDefinitionKey = "test-case"),
            group = group,
            order = 0
        )
        val caseDefinition = mock<CaseDefinition>()

        whenever(memberRepository.findByIdGroupKeyOrderByOrderAsc(groupKey)).thenReturn(listOf(member))
        whenever(caseDefinitionService.getActiveCaseDefinition("test-case")).thenReturn(caseDefinition)
        whenever(authorizationService.hasPermission(any<AuthorizationRequest<CaseDefinition>>()))
            .thenThrow(RuntimeException("Database error"))

        assertThrows<RuntimeException> {
            service.getAccessibleMembers(groupKey)
        }
    }

    @Test
    fun `getListColumns returns effective sortable and default sort`() {
        val groupKey = "test_group"
        mockAccessibleGroup(groupKey)
        mockColumns(
            groupKey,
            column(groupKey, "created", true, ColumnDefaultSort.ASC) to listOf("a" to "case:createdOn", "b" to "case:createdOn"),
            column(groupKey, "legacy", true, ColumnDefaultSort.DESC) to listOf("a" to "doc:street"),
            column(groupKey, "mixed", true, null) to listOf("a" to "case:createdOn", "b" to "case:modifiedOn"),
            column(groupKey, "plain", false, null) to listOf("a" to "doc:street"),
        )

        val result = service.getListColumns(groupKey).associateBy { it.key }

        assertTrue(result.getValue("created").sortable)
        assertEquals(ColumnDefaultSort.ASC, result.getValue("created").defaultSort)
        assertFalse(result.getValue("legacy").sortable)
        assertNull(result.getValue("legacy").defaultSort)
        assertFalse(result.getValue("mixed").sortable)
        assertFalse(result.getValue("plain").sortable)
    }

    @Test
    fun `search rewrites column keys to case paths and drops non-sortable keys`() {
        val groupKey = "test_group"
        mockAccessibleGroup(groupKey)
        mockColumns(
            groupKey,
            column(groupKey, "created", true, null) to listOf("test-case" to "case:createdOn"),
            column(groupKey, "status", true, null) to listOf("test-case" to "case:internalStatus"),
            column(groupKey, "legacy", true, null) to listOf("test-case" to "doc:street"),
            column(groupKey, "plain", false, null) to listOf("test-case" to "case:createdOn"),
        )
        whenever(searchFieldRepository.findByGroupKeyOrderByOrderAsc(groupKey)).thenReturn(emptyList())
        whenever(searchFieldPathMappingRepository.findByIdGroupSearchFieldIdIn(any())).thenReturn(emptyList())
        val captor = argumentCaptor<Pageable>()
        whenever(documentSearchService.search(any(), any(), any(), any(), any(), captor.capture()))
            .thenReturn(PageImpl(emptyList()))

        service.search(
            groupKey,
            SearchWithConfigRequest(),
            PageRequest.of(
                1, 5,
                Sort.by(
                    Sort.Order.desc("status"), Sort.Order.asc("legacy"), Sort.Order.asc("plain"),
                    Sort.Order.asc("unknown"), Sort.Order.asc("created")
                )
            )
        )

        val pageable = captor.firstValue
        assertEquals(1, pageable.pageNumber)
        assertEquals(5, pageable.pageSize)
        assertEquals(
            listOf(Sort.Order.desc("case:internalStatus"), Sort.Order.asc("case:createdOn")),
            pageable.sort.toList()
        )
    }

    @Test
    fun `search translates the sort of unpaged pageables and keeps unsorted pageables`() {
        val groupKey = "test_group"
        mockAccessibleGroup(groupKey)
        mockColumns(groupKey, column(groupKey, "created", true, null) to listOf("test-case" to "case:createdOn"))
        whenever(searchFieldRepository.findByGroupKeyOrderByOrderAsc(groupKey)).thenReturn(emptyList())
        whenever(searchFieldPathMappingRepository.findByIdGroupSearchFieldIdIn(any())).thenReturn(emptyList())
        val captor = argumentCaptor<Pageable>()
        whenever(documentSearchService.search(any(), any(), any(), any(), any(), captor.capture()))
            .thenReturn(PageImpl(emptyList()))

        service.search(
            groupKey,
            SearchWithConfigRequest(),
            Pageable.unpaged(Sort.by(Sort.Order.desc("created"), Sort.Order.asc("unknown")))
        )
        service.search(groupKey, SearchWithConfigRequest(), PageRequest.of(0, 10))

        assertTrue(captor.firstValue.isUnpaged)
        assertEquals(listOf(Sort.Order.desc("case:createdOn")), captor.firstValue.sort.toList())
        assertTrue(captor.secondValue.sort.isUnsorted)
    }

    private fun column(groupKey: String, key: String, sortable: Boolean, defaultSort: ColumnDefaultSort?) =
        GroupListColumn(
            id = GroupListColumnId(groupKey = groupKey, columnKey = key),
            title = key,
            displayType = DisplayType("string", EmptyDisplayTypeParameter()),
            sortable = sortable,
            defaultSort = defaultSort,
            order = 0,
            exportable = false
        )

    private fun mockColumns(groupKey: String, vararg columns: Pair<GroupListColumn, List<Pair<String, String>>>) {
        whenever(listColumnRepository.findByIdGroupKeyOrderByOrderAsc(groupKey)).thenReturn(columns.map { it.first })
        whenever(listColumnPathMappingRepository.findByIdGroupKey(groupKey)).thenReturn(
            columns.flatMap { (column, mappings) ->
                mappings.map { (definitionKey, path) ->
                    GroupListColumnPathMapping(
                        id = GroupListColumnPathMappingId(groupKey, column.id.columnKey, definitionKey),
                        path = path
                    )
                }
            }
        )
    }

    private fun createTestGroup(key: String): CaseDefinitionGroup {
        return CaseDefinitionGroup(
            key = key,
            title = "Test Group",
            description = null,
            order = 0,
            createdBy = "admin"
        )
    }

    private fun mockAccessibleGroup(groupKey: String) {
        val group = createTestGroup(groupKey)
        val member = CaseDefinitionGroupMember(
            id = CaseDefinitionGroupMemberId(groupKey = groupKey, caseDefinitionKey = "test-case"),
            group = group,
            order = 0
        )
        val caseDefinition = mock<CaseDefinition>()

        whenever(memberRepository.findByIdGroupKeyOrderByOrderAsc(groupKey)).thenReturn(listOf(member))
        whenever(caseDefinitionService.getActiveCaseDefinition("test-case")).thenReturn(caseDefinition)
        whenever(authorizationService.hasPermission(any<AuthorizationRequest<CaseDefinition>>())).thenReturn(true)
    }
}
