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

package com.ritense.case_.domain.migration

import com.ritense.BaseIntegrationTest
import com.ritense.case_.repository.CaseDefinitionMigrationRepository
import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.valtimo.contract.blueprint.migration.BlueprintMigrationId
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.semver4j.Semver
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional

/** Goes through Hibernate, so it fails if Valtimo's JSON format mapper is not the one in use: Hibernate's own writes each condition as `{}`. */
@Transactional
class CaseDefinitionMigrationConditionsIntTest @Autowired constructor(
    private val caseDefinitionMigrationRepository: CaseDefinitionMigrationRepository,
    private val entityManager: EntityManager,
) : BaseIntegrationTest() {

    @Test
    fun `nested conditions survive a save and a reload`() {
        val id = BlueprintMigrationId(BlueprintType.CASE, "conditions-case", Semver("2.0.0"), "nested-conditions")
        val conditions = listOf(
            MigrationCondition("doc:/scenario", "==", "genest"),
            AnyOfMigrationCondition(
                listOf(
                    MigrationCondition("doc:/spoed", "==", true),
                    AllOfMigrationCondition(listOf(MigrationCondition("doc:/oppervlakte", ">=", 50))),
                )
            ),
        )

        caseDefinitionMigrationRepository.saveAndFlush(
            CaseDefinitionMigration(
                id = id,
                sourceKey = "conditions-case",
                sourceVersionTag = Semver("1.0.0"),
                conditions = conditions,
            )
        )
        entityManager.clear()

        assertThat(caseDefinitionMigrationRepository.findById(id).orElseThrow().conditions).isEqualTo(conditions)
    }
}
