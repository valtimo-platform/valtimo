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

package com.ritense.processdocument.migration

import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.valtimo.contract.blueprint.migration.UndeployedRunningProcessResolver
import com.ritense.valtimo.contract.database.QueryDialectHelper
import com.ritense.valtimo.operaton.domain.OperatonExecution
import com.ritense.valtimo.operaton.domain.OperatonProcessDefinition
import jakarta.persistence.EntityManager
import jakarta.persistence.Tuple
import java.util.UUID

/** The processes cases of a case definition version run under their case id as business key, minus the ones that version deploys — after the 13 upgrade, typically the global subprocesses the upgrade never copied. */
class CaseUndeployedRunningProcessResolver(
    private val entityManager: EntityManager,
    private val queryDialectHelper: QueryDialectHelper,
    private val caseProcessDefinitionBlueprintResolver: CaseProcessDefinitionBlueprintResolver,
) : UndeployedRunningProcessResolver {

    override fun supports(blueprintType: BlueprintType) = blueprintType == BlueprintType.CASE

    override fun resolveUndeployedRunningProcesses(blueprintId: BlueprintId): Map<String, String> {
        val deployed = caseProcessDefinitionBlueprintResolver.resolveProcessDefinitions(blueprintId).keys
        return runningDefinitionsOf(blueprintId)
            .filterNot { it.key in deployed }
            .groupBy { it.key }
            .mapValues { (_, definitions) -> definitions.maxBy { it.version }.id }
    }

    private fun runningDefinitionsOf(blueprintId: BlueprintId): List<RunningDefinition> {
        val cb = entityManager.criteriaBuilder
        val query = cb.createTupleQuery()
        val execution = query.from(OperatonExecution::class.java)
        val definition = execution.join<OperatonExecution, OperatonProcessDefinition>("processDefinition")
        val document = query.from(JsonSchemaDocument::class.java)
        val documentBlueprint = document.get<Any>("documentDefinitionId").get<Any>("blueprintId")

        query.multiselect(
            definition.get<String>("key"),
            definition.get<String>("id"),
            definition.get<Int>("version"),
        ).distinct(true).where(
            // Process-instance rows only; child executions repeat the business key.
            cb.equal(
                execution.get<String>("id"),
                execution.get<OperatonExecution>("processInstance").get<String>("id"),
            ),
            // The document side converted, never the business key: a non-UUID key would fail the cast.
            cb.equal(
                execution.get<String>("businessKey"),
                queryDialectHelper.uuidToString(cb, document.get<Any>("id").get<UUID>("id")),
            ),
            cb.equal(documentBlueprint.get<BlueprintType>("blueprintType"), blueprintId.blueprintType()),
            cb.equal(documentBlueprint.get<String>("blueprintKey"), blueprintId.getIdKey()),
            cb.equal(documentBlueprint.get<Any>("blueprintVersionTag"), blueprintId.blueprintVersionTag()),
        )

        return entityManager.createQuery(query).resultList.map { tuple: Tuple ->
            RunningDefinition(
                key = tuple.get(0, String::class.java),
                id = tuple.get(1, String::class.java),
                version = tuple.get(2, Int::class.javaObjectType),
            )
        }
    }

    private data class RunningDefinition(val key: String, val id: String, val version: Int)
}
