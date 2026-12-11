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

package com.ritense.buildingblock.exception

import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.web.rest.error.ProblemException
import org.springframework.http.HttpStatus

class BuildingBlockDefinitionInUseException(
    buildingBlockDefinitionId: BuildingBlockDefinitionId,
    references: List<BuildingBlockDefinitionReference>,
) : ProblemException(
    null,
    "Building block is in use",
    HttpStatus.CONFLICT,
    "This building block is used by: " +
        references.joinToString("; ") { it.describe() } +
        ". Remove these references before deleting.",
    null,
    mapOf(
        "buildingBlockDefinitionId" to buildingBlockDefinitionId.toString(),
        "references" to references.map { it.toMap() },
    ),
)

sealed interface BuildingBlockDefinitionReference {
    val type: Type

    fun describe(): String

    fun toMap(): Map<String, Any>

    enum class Type {
        CASE_LINK,
        STARTABLE_ITEM,
        PROCESS_LINK,
        INSTANCE,
    }

    data class CaseLink(
        val caseDefinitionKey: String,
        val versionTag: String,
    ) : BuildingBlockDefinitionReference {
        override val type = Type.CASE_LINK

        override fun describe() = "case definition '$caseDefinitionKey' version $versionTag"

        override fun toMap() = mapOf(
            "type" to type.name,
            "caseDefinitionKey" to caseDefinitionKey,
            "versionTag" to versionTag,
        )
    }

    data class StartableItem(
        val caseDefinitionKey: String,
        val versionTag: String,
    ) : BuildingBlockDefinitionReference {
        override val type = Type.STARTABLE_ITEM

        override fun describe() = "case action in case definition '$caseDefinitionKey' version $versionTag"

        override fun toMap() = mapOf(
            "type" to type.name,
            "caseDefinitionKey" to caseDefinitionKey,
            "versionTag" to versionTag,
        )
    }

    data class ProcessLink(
        val processDefinitionId: String,
        val activityId: String,
        val processDefinitionKey: String? = null,
        val processDefinitionName: String? = null,
        val owner: ProcessOwner? = null,
    ) : BuildingBlockDefinitionReference {
        override val type = Type.PROCESS_LINK

        override fun describe(): String {
            val process = processDefinitionName ?: processDefinitionKey ?: processDefinitionId
            val ownedBy = when (owner?.type) {
                ProcessOwner.Type.CASE_DEFINITION -> " of case definition '${owner.key}' version ${owner.versionTag}"
                ProcessOwner.Type.BUILDING_BLOCK -> " of building block '${owner.key}' version ${owner.versionTag}"
                null -> ""
            }
            return "process link in process '$process'$ownedBy (activity '$activityId')"
        }

        override fun toMap() = buildMap<String, Any> {
            put("type", type.name)
            put("processDefinitionId", processDefinitionId)
            processDefinitionKey?.let { put("processDefinitionKey", it) }
            processDefinitionName?.let { put("processDefinitionName", it) }
            owner?.let {
                put("ownerType", it.type.name)
                put("ownerKey", it.key)
                put("ownerVersionTag", it.versionTag)
            }
            put("activityId", activityId)
        }
    }

    data class ProcessOwner(
        val type: Type,
        val key: String,
        val versionTag: String,
    ) {
        enum class Type {
            CASE_DEFINITION,
            BUILDING_BLOCK,
        }
    }

    data class Instances(
        val count: Long,
    ) : BuildingBlockDefinitionReference {
        override val type = Type.INSTANCE

        override fun describe() = if (count == 1L) "1 building block instance" else "$count building block instances"

        override fun toMap() = mapOf(
            "type" to type.name,
            "count" to count,
        )
    }
}
