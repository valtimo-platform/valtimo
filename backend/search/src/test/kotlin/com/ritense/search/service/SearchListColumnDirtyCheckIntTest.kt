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

package com.ritense.search.service

import com.ritense.search.BaseIntegrationTest
import com.ritense.search.domain.DisplayType
import com.ritense.search.domain.EmptyDisplayTypeParameter
import com.ritense.search.domain.SearchListColumn
import jakarta.persistence.EntityManager
import jakarta.persistence.EntityManagerFactory
import jakarta.persistence.PersistenceContext
import org.assertj.core.api.Assertions.assertThat
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID

class SearchListColumnDirtyCheckIntTest : BaseIntegrationTest() {

    @Autowired
    lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    @PersistenceContext
    lateinit var entityManager: EntityManager

    @Test
    fun `an unchanged list column with an empty display type parameter is not updated on flush`() {
        val column = SearchListColumn(
            ownerId = "dirty-check-${UUID.randomUUID()}",
            key = "status",
            title = "Status",
            path = "doc:status",
            displayType = DisplayType("text", EmptyDisplayTypeParameter()),
            sortable = false,
            order = 1,
        )
        transactionTemplate.executeWithoutResult { entityManager.persist(column) }

        val statistics = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        val statisticsWereEnabled = statistics.isStatisticsEnabled
        try {
            statistics.isStatisticsEnabled = true
            statistics.clear()
            transactionTemplate.executeWithoutResult {
                requireNotNull(entityManager.find(SearchListColumn::class.java, column.id))
                entityManager.flush()
            }

            assertThat(statistics.entityUpdateCount).`as`("updates for an unchanged column").isZero()
        } finally {
            statistics.isStatisticsEnabled = statisticsWereEnabled
            transactionTemplate.executeWithoutResult {
                entityManager.remove(entityManager.find(SearchListColumn::class.java, column.id))
            }
        }
    }
}
