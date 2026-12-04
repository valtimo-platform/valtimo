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

package com.ritense.valtimo.contract.blueprint.migration

import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.blueprint.BlueprintType

/** Processes a blueprint version's instances run but that version does not deploy (e.g. pre-13 global processes). Valid plan sources: execution matches by key + business key. */
interface UndeployedRunningProcessResolver {

    fun supports(blueprintType: BlueprintType): Boolean

    /** Key -> newest running definition id. Excludes keys [blueprintId] deploys. */
    fun resolveUndeployedRunningProcesses(blueprintId: BlueprintId): Map<String, String>
}
