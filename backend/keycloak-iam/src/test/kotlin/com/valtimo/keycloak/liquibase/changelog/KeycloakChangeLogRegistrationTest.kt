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

package com.valtimo.keycloak.liquibase.changelog

import org.junit.jupiter.api.Test
import org.springframework.boot.EnvironmentPostProcessor
import org.springframework.core.io.support.SpringFactoriesLoader
import kotlin.test.assertEquals

// Change logs read Keycloak settings from the environment they capture as post-processor.
class KeycloakChangeLogRegistrationTest {

    @Test
    fun `every Keycloak change log is registered as a Boot 4 environment post-processor`() {
        val registered = SpringFactoriesLoader.forDefaultResourceLocation(javaClass.classLoader)
            .load(EnvironmentPostProcessor::class.java, null, SpringFactoriesLoader.FailureHandler.handleMessage { _, _ -> })
            .filterIsInstance<AbstractMigrateWithKeycloakChangeLog>()
            .map { it::class.java }
            .toSet()

        assertEquals(
            setOf(
                ChangeLog20251113MigrateActHiTaskAssigneeToUsername::class.java,
                ChangeLog20251113MigrateActRuTaskAssigneeToUsername::class.java,
                ChangeLog20251113MigrateIntermediateSubmissionCreatedByEditedByToUsername::class.java,
                ChangeLog20251113MigrateJsonSchemaDocumentAssigneeToUserId::class.java,
                ChangeLog20251113MigrateNoteCreatedByToUsername::class.java,
                ChangeLog20251113MigrateUserSettingsToUsername::class.java,
            ),
            registered
        )
    }
}
