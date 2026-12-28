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

import com.ritense.authorization.AuthorizationContext
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.request.EntityAuthorizationRequest
import com.ritense.case.domain.CaseListColumn
import com.ritense.case.domain.QuickSearch
import com.ritense.case.repository.CaseDefinitionListColumnRepository
import com.ritense.case.repository.QuickSearchRepository
import com.ritense.case.web.rest.dto.CaseDefinitionQuickSearchDto
import com.ritense.case.web.rest.dto.CaseListRowDto
import com.ritense.case_.authorization.CaseDefinitionActionProvider
import com.ritense.case_.domain.definition.CaseDefinition
import com.ritense.document.domain.Document
import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.document.domain.search.SearchWithConfigRequest
import com.ritense.document.service.DocumentSearchService
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valueresolver.IsolatedValueResolverService
import com.ritense.valueresolver.ValueResolverResult
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate

@Transactional(readOnly = true)
@Service
@SkipComponentScan
class CaseInstanceService(
    private val caseDefinitionService: CaseDefinitionService,
    private val caseDefinitionListColumnRepository: CaseDefinitionListColumnRepository,
    private val quickSearchRepository: QuickSearchRepository,
    private val documentSearchService: DocumentSearchService,
    private val isolatedValueResolver: IsolatedValueResolverService,
    private val authorizationService: AuthorizationService,
    transactionManager: PlatformTransactionManager,
) {
    private val readOnlyTx = TransactionTemplate(transactionManager).apply { isReadOnly = true }

    @Transactional(propagation = Propagation.SUPPORTS)
    fun search(
        caseDefinitionKey: String,
        searchRequest: SearchWithConfigRequest,
        pageable: Pageable
    ): Page<CaseListRowDto> {
        // No authorization on this level, as we have to fully rely on the documentSearchService for filtering results
        val (caseListColumns, searchResults) = readOnlyTx.execute {
            val caseListColumns = caseDefinitionListColumnRepository.findByIdCaseDefinitionKeyOrderByOrderAsc(
                caseDefinitionKey
            )
            val newPageable = mutatePageable(caseListColumns, pageable)
            caseListColumns to documentSearchService.search(
                caseDefinitionKey,
                BlueprintType.CASE,
                searchRequest,
                newPageable
            )
        }!!
        val lazySupplierMap = searchResults
            .map { it.definitionId().caseDefinitionId() }
            .toSet()
            .associate { it.toString() to lazySupplier { caseDefinitionService.getCaseDefinition(it) } }


        val documentPaths = searchResults.associate { document ->
            document.id().id.toString() to caseListColumns.map { it.path }
        }
        val resolvedByDocument = runWithoutAuthorization {
            isolatedValueResolver.resolveValuesOrNullIsolated(documentPaths)
        }

        return searchResults
            .map { document ->
                toCaseListRowDto(
                    document,
                    caseListColumns,
                    resolvedByDocument.getValue(document.id().id.toString()),
                    lazySupplierMap[document.definitionId().caseDefinitionId().toString()]!!
                )
            }
    }

    @Transactional
    fun storeQuickSearch(
        caseDefinitionKey: String,
        request: CaseDefinitionQuickSearchDto,
        currentUserId: String,
    ) {
        val caseDefinition = AuthorizationContext.runWithoutAuthorization {
            caseDefinitionService.getActiveCaseDefinition(caseDefinitionKey)
        }

        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                CaseDefinition::class.java,
                CaseDefinitionActionProvider.VIEW_LIST,
                caseDefinition
            )
        )

        require(
            !quickSearchRepository.existsByCaseDefinitionKeyAndUserIdAndTitle(
                caseDefinitionKey = caseDefinitionKey,
                userId = currentUserId,
                title = request.title
            )
        ) {
            "Failed to create quick search. A quick search for this user, for this case definition key, " +
                "with this title, already exists."
        }

        quickSearchRepository.save(
            QuickSearch(
                queryPath = request.queryPath,
                title = request.title,
                caseDefinitionKey = caseDefinitionKey,
                userId = currentUserId,
            )
        )
    }
    @Transactional
    fun deleteQuickSearch(
        caseDefinitionKey: String,
        currentUserId: String,
        quickSearchTitle: String,
    ) {

        val caseDefinition = AuthorizationContext.runWithoutAuthorization {
            caseDefinitionService.getActiveCaseDefinition(caseDefinitionKey)
        }

        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                CaseDefinition::class.java,
                CaseDefinitionActionProvider.VIEW_LIST,
                caseDefinition
            )
        )

        require(
            quickSearchRepository.existsByCaseDefinitionKeyAndUserIdAndTitle(
                caseDefinitionKey = caseDefinitionKey,
                userId = currentUserId,
                title = quickSearchTitle
            )
        ) {
            "Failed to delete quick search. A quick search for this user, for this case definition key, " +
                "with this title, already exists."
        }

        quickSearchRepository.deleteByCaseDefinitionKeyAndUserIdAndTitle(
            caseDefinitionKey,
            currentUserId,
            quickSearchTitle
        )
    }

    fun getQuickSearchList(caseDefinitionKey: String, currentUserId: String): List<QuickSearch> {

        val caseDefinition = AuthorizationContext.runWithoutAuthorization {
            caseDefinitionService.getActiveCaseDefinition(caseDefinitionKey)
        }
        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                CaseDefinition::class.java,
                CaseDefinitionActionProvider.VIEW_LIST,
                caseDefinition
            )
        )

        return quickSearchRepository.findAllByCaseDefinitionKeyAndUserId(caseDefinitionKey, currentUserId)
    }

    private fun mutatePageable(caseListColumns: Collection<CaseListColumn>, pageable: Pageable): PageRequest {
        val newSortOrders = pageable.sort.map { sortOrder ->
            val sortKey = sortOrder.property.removePrefix("$.")
            val caseListColumn = caseListColumns.find { caseListColumn -> caseListColumn.id.key == sortKey }
            val sortingProperty = caseListColumn?.path ?: sortOrder.property
            Sort.Order(sortOrder.direction, sortingProperty, sortOrder.nullHandling)
        }
        val newSort = Sort.by(newSortOrders.toMutableList())
        return PageRequest.of(pageable.pageNumber, pageable.pageSize, newSort)
    }

    private fun toCaseListRowDto(
        document: Document,
        caseListColumns: List<CaseListColumn>,
        resolvedValues: ValueResolverResult,
        caseSupplier: () -> CaseDefinition
    ): CaseListRowDto {
        val items = caseListColumns.map { caseListColumn ->
            CaseListRowDto.CaseListItemDto(
                caseListColumn.id.key,
                resolvedValues.values[caseListColumn.path],
                caseListColumn.path in resolvedValues.failedKeys
            )
        }.toMutableList()

        if (items.none { it.key == "assigneeFullName" } && caseSupplier().canHaveAssignee) {
            items.add(CaseListRowDto.CaseListItemDto("assigneeFullName", document.assigneeFullName()))
        }

        return CaseListRowDto(document.id().toString(), items)
    }

    private fun <T> lazySupplier(delegate: () -> T) = object : () -> T {
        private val value by lazy(delegate)

        override fun invoke() = value
    }
}
