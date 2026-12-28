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

import com.ritense.BaseIntegrationTest
import com.ritense.authorization.Action
import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.request.EntityAuthorizationRequest
import com.ritense.case.domain.CaseListColumn
import com.ritense.case.domain.CaseListColumnId
import com.ritense.case.domain.ColumnDefaultSort
import com.ritense.case.repository.CaseDefinitionListColumnRepository
import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.document.domain.search.SearchWithConfigRequest
import com.ritense.search.domain.DisplayType
import com.ritense.search.domain.EmptyDisplayTypeParameter
import com.ritense.valtimo.contract.authentication.ManageableUser
import com.ritense.valtimo.contract.authentication.model.ValtimoUserBuilder
import com.ritense.valueresolver.ValueResolverFactory
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.util.function.Function
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Import(CaseInstanceServiceIntTest.ValueResolverTestConfiguration::class)
class CaseInstanceServiceIntTest @Autowired constructor(
    private val caseInstanceService: CaseInstanceService,
    private val caseDefinitionListColumnRepository: CaseDefinitionListColumnRepository,
    private val transactionManager: PlatformTransactionManager,
    private val poisoningValueResolverFactory: PoisoningValueResolverFactory,
    private val connectionCountingValueResolverFactory: ConnectionCountingValueResolverFactory,
) : BaseIntegrationTest() {

    private lateinit var currentUser: ManageableUser

    @BeforeEach
    fun setUp() {
        currentUser = ValtimoUserBuilder()
            .id(CURRENT_USER)
            .username(CURRENT_USER)
            .roles(listOf(FULL_ACCESS_ROLE))
            .build()

        whenever(userManagementService.getCurrentUser()).thenReturn(currentUser)
        whenever(userManagementService.currentUser).thenReturn(currentUser)
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = [FULL_ACCESS_ROLE])
    fun `should hold a single connection while resolving column values`() {
        withOnlyListColumns(listColumn("connections", "connections:someField")) {
            createDocument(definition(), """{"street": "Sesame Street"}""")
            connectionCountingValueResolverFactory.startCounting()

            caseInstanceService.search(CASE_DEFINITION_NAME, SearchWithConfigRequest(), Pageable.ofSize(10))

            assertEquals(1, connectionCountingValueResolverFactory.maxConnectionsAddedDuringResolution)
        }
    }

    @Test
    @Transactional
    @WithMockUser(username = USERNAME, authorities = [FULL_ACCESS_ROLE])
    fun `should resolve values during search without extra permissions`() {
        documentRepository.deleteAll()
        caseDefinitionListColumnRepository.deleteByIdCaseDefinitionKey(CASE_DEFINITION_NAME)

        val caseListColumn = caseDefinitionListColumnRepository.save(
            CaseListColumn(
                id = CaseListColumnId(CASE_DEFINITION_NAME, "perm-field"),
                title = "Permission based field",
                path = "perm:someField",
                displayType = DisplayType("string", EmptyDisplayTypeParameter()),
                sortable = true,
                defaultSort = ColumnDefaultSort.ASC,
                order = 0,
                exportable = false
            )
        )

        val document = createDocument(definition(), """{"street": "Sesame Street"}""")

        val result = caseInstanceService.search(
            CASE_DEFINITION_NAME,
            SearchWithConfigRequest(),
            Pageable.ofSize(10)
        )

        assertEquals(1, result.totalElements)
        val row = result.content.first { it.id == document.id().toString() }
        assertEquals("dummy-permission-value", row.items.first { it.key == caseListColumn.id.key }.value)
    }

    private fun deleteListColumnsInOwnTransaction() {
        TransactionTemplate(transactionManager).executeWithoutResult {
            caseDefinitionListColumnRepository.deleteByIdCaseDefinitionKey(CASE_DEFINITION_NAME)
        }
    }

    private fun withOnlyListColumns(vararg columns: CaseListColumn, block: () -> Unit) {
        val originalColumns = caseDefinitionListColumnRepository
            .findByIdCaseDefinitionKeyOrderByOrderAsc(CASE_DEFINITION_NAME)
        documentRepository.deleteAll()
        deleteListColumnsInOwnTransaction()
        caseDefinitionListColumnRepository.saveAll(columns.toList())
        try {
            block()
        } finally {
            documentRepository.deleteAll()
            deleteListColumnsInOwnTransaction()
            caseDefinitionListColumnRepository.saveAll(originalColumns)
        }
    }

    private fun listColumn(key: String, path: String) = CaseListColumn(
        id = CaseListColumnId(CASE_DEFINITION_NAME, key),
        title = key,
        path = path,
        displayType = DisplayType("string", EmptyDisplayTypeParameter()),
        sortable = false,
        defaultSort = null,
        order = 0,
        exportable = false
    )

    @Test
    @WithMockUser(username = USERNAME, authorities = [FULL_ACCESS_ROLE])
    fun `should return null for column whose resolver fails`() {
        // Not transactional: restore imported columns other tests rely on
        val originalColumns = caseDefinitionListColumnRepository
            .findByIdCaseDefinitionKeyOrderByOrderAsc(CASE_DEFINITION_NAME)
        documentRepository.deleteAll()
        deleteListColumnsInOwnTransaction()

        caseDefinitionListColumnRepository.save(
            CaseListColumn(
                id = CaseListColumnId(CASE_DEFINITION_NAME, "street"),
                title = "Street",
                path = "doc:street",
                displayType = DisplayType("string", EmptyDisplayTypeParameter()),
                sortable = false,
                defaultSort = null,
                order = 0,
                exportable = false
            )
        )
        caseDefinitionListColumnRepository.save(
            CaseListColumn(
                id = CaseListColumnId(CASE_DEFINITION_NAME, "failing"),
                title = "Failing",
                path = "failing:someField",
                displayType = DisplayType("string", EmptyDisplayTypeParameter()),
                sortable = false,
                defaultSort = null,
                order = 1,
                exportable = false
            )
        )

        try {
            val document = createDocument(definition(), """{"street": "Sesame Street"}""")

            val result = caseInstanceService.search(
                CASE_DEFINITION_NAME,
                SearchWithConfigRequest(),
                Pageable.ofSize(10)
            )

            assertEquals(1, result.totalElements)
            val row = result.content.first { it.id == document.id().toString() }
            assertEquals("Sesame Street", row.items.first { it.key == "street" }.value)
            assertNull(row.items.first { it.key == "failing" }.value)
        } finally {
            documentRepository.deleteAll()
            deleteListColumnsInOwnTransaction()
            caseDefinitionListColumnRepository.saveAll(originalColumns)
        }
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = [FULL_ACCESS_ROLE])
    fun `should flag a poisoning resolver column as failed while another row still resolves`() {
        // Not transactional: the poisoning column marks the read-only transaction rollback-only,
        // so the search must survive the real commit boundary rather than 500.
        val originalColumns = caseDefinitionListColumnRepository
            .findByIdCaseDefinitionKeyOrderByOrderAsc(CASE_DEFINITION_NAME)
        documentRepository.deleteAll()
        deleteListColumnsInOwnTransaction()

        caseDefinitionListColumnRepository.save(
            CaseListColumn(
                id = CaseListColumnId(CASE_DEFINITION_NAME, "street"),
                title = "Street",
                path = "doc:street",
                displayType = DisplayType("string", EmptyDisplayTypeParameter()),
                sortable = false,
                defaultSort = null,
                order = 0,
                exportable = false
            )
        )
        caseDefinitionListColumnRepository.save(
            CaseListColumn(
                id = CaseListColumnId(CASE_DEFINITION_NAME, "poison"),
                title = "Poison",
                path = "poison:someField",
                displayType = DisplayType("string", EmptyDisplayTypeParameter()),
                sortable = false,
                defaultSort = null,
                order = 1,
                exportable = false
            )
        )

        try {
            val healthyDocument = createDocument(definition(), """{"street": "Sesame Street"}""")
            val poisoningDocument = createDocument(definition(), """{"street": "Evergreen Terrace"}""")
            poisoningValueResolverFactory.poisonDocumentId = poisoningDocument.id().id.toString()

            val result = caseInstanceService.search(
                CASE_DEFINITION_NAME,
                SearchWithConfigRequest(),
                Pageable.ofSize(10)
            )

            assertEquals(2, result.totalElements)

            val poisoningRow = result.content.first { it.id == poisoningDocument.id().toString() }
            val poisonCell = poisoningRow.items.first { it.key == "poison" }
            assertNull(poisonCell.value)
            assertTrue(poisonCell.failed)

            val healthyRow = result.content.first { it.id == healthyDocument.id().toString() }
            val healthyStreetCell = healthyRow.items.first { it.key == "street" }
            assertEquals("Sesame Street", healthyStreetCell.value)
            assertFalse(healthyStreetCell.failed)
        } finally {
            poisoningValueResolverFactory.poisonDocumentId = null
            documentRepository.deleteAll()
            deleteListColumnsInOwnTransaction()
            caseDefinitionListColumnRepository.saveAll(originalColumns)
        }
    }

    @Test
    @Transactional
    @WithMockUser(username = USERNAME, authorities = [FULL_ACCESS_ROLE])
    fun `should sort by column path when sort property is column key`() {
        documentRepository.deleteAll()
        caseDefinitionListColumnRepository.deleteByIdCaseDefinitionKey(CASE_DEFINITION_NAME)

        caseDefinitionListColumnRepository.save(
            CaseListColumn(
                id = CaseListColumnId(CASE_DEFINITION_NAME, "street"),
                title = "Street",
                path = "doc:street",
                displayType = DisplayType("string", EmptyDisplayTypeParameter()),
                sortable = true,
                defaultSort = null,
                order = 0,
                exportable = false
            )
        )

        val doc1 = createDocument(definition(), """{"street": "Zebra Lane"}""")
        val doc2 = createDocument(definition(), """{"street": "Apple Street"}""")
        val doc3 = createDocument(definition(), """{"street": "Maple Avenue"}""")

        val resultAsc = caseInstanceService.search(
            CASE_DEFINITION_NAME,
            SearchWithConfigRequest(),
            PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "street"))
        )

        assertEquals(3, resultAsc.totalElements)
        assertEquals(doc2.id().toString(), resultAsc.content[0].id)
        assertEquals(doc3.id().toString(), resultAsc.content[1].id)
        assertEquals(doc1.id().toString(), resultAsc.content[2].id)

        val resultDesc = caseInstanceService.search(
            CASE_DEFINITION_NAME,
            SearchWithConfigRequest(),
            PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "street"))
        )

        assertEquals(3, resultDesc.totalElements)
        assertEquals(doc1.id().toString(), resultDesc.content[0].id)
        assertEquals(doc3.id().toString(), resultDesc.content[1].id)
        assertEquals(doc2.id().toString(), resultDesc.content[2].id)
    }

    companion object {
        private const val CASE_DEFINITION_NAME = "house"
        private const val CURRENT_USER = "case-instance-search-user"
    }

    @TestConfiguration
    class ValueResolverTestConfiguration {
        @Bean
        fun permissionCheckingValueResolverFactory(
            authorizationService: AuthorizationService
        ): ValueResolverFactory {
            return PermissionCheckingValueResolverFactory(authorizationService)
        }

        @Bean
        fun failingValueResolverFactory(): ValueResolverFactory {
            return FailingValueResolverFactory()
        }

        @Bean
        fun poisoningTransactionalOperation(): PoisoningTransactionalOperation {
            return PoisoningTransactionalOperation()
        }

        @Bean
        fun connectionCountingValueResolverFactory(
            threadConnectionCounter: ThreadConnectionCounter
        ): ConnectionCountingValueResolverFactory {
            return ConnectionCountingValueResolverFactory(threadConnectionCounter)
        }

        companion object {
            @Bean
            @JvmStatic
            fun threadConnectionCounter(): ThreadConnectionCounter {
                return ThreadConnectionCounter()
            }
        }

        @Bean
        fun poisoningValueResolverFactory(
            poisoningTransactionalOperation: PoisoningTransactionalOperation
        ): PoisoningValueResolverFactory {
            return PoisoningValueResolverFactory(poisoningTransactionalOperation)
        }
    }

    class PermissionCheckingValueResolverFactory(
        private val authorizationService: AuthorizationService
    ) : ValueResolverFactory {
        override fun supportedPrefix(): String = "perm"

        override fun createResolver(documentId: String): Function<String, Any?> {
            authorizationService.requirePermission(
                EntityAuthorizationRequest(
                    JsonSchemaDocument::class.java,
                    Action("some-action")
                )
            )
            return Function { "dummy-permission-value" }
        }
    }

    class FailingValueResolverFactory : ValueResolverFactory {
        override fun supportedPrefix(): String = "failing"

        override fun createResolver(documentId: String): Function<String, Any?> {
            throw IllegalStateException("Simulated Zaken API failure")
        }
    }

    open class PoisoningTransactionalOperation {
        // Nested @Transactional(REQUIRED) that throws: Spring marks the surrounding read-only
        // transaction rollback-only, reproducing the real #983 persistence-poisoning trigger.
        @Transactional(propagation = Propagation.REQUIRED)
        open fun poison() {
            throw DataIntegrityViolationException("Simulated persistence failure")
        }
    }

    class PoisoningValueResolverFactory(
        private val poisoningOperation: PoisoningTransactionalOperation
    ) : ValueResolverFactory {

        var poisonDocumentId: String? = null

        override fun supportedPrefix(): String = "poison"

        override fun createResolver(documentId: String): Function<String, Any?> {
            if (documentId == poisonDocumentId) {
                poisoningOperation.poison()
            }
            return Function { "resolved-poison-value" }
        }
    }
}
