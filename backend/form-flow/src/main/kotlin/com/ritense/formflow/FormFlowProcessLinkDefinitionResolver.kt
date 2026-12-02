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

package com.ritense.formflow

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.document.service.DocumentService
import com.ritense.formflow.domain.FormFlowProcessLink
import com.ritense.formflow.domain.definition.FormFlowDefinition
import com.ritense.formflow.service.FormFlowService
import com.ritense.processdocument.domain.ProcessDefinitionId
import com.ritense.processdocument.service.ProcessDefinitionCaseDefinitionService
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.operaton.domain.OperatonProcessDefinition
import com.ritense.valtimo.operaton.service.OperatonRepositoryService
import java.util.UUID

internal class FormFlowProcessLinkDefinitionResolver(
    private val formFlowService: FormFlowService,
    private val repositoryService: OperatonRepositoryService,
    private val processDefinitionCaseDefinitionService: ProcessDefinitionCaseDefinitionService,
    private val documentService: DocumentService,
) {

    fun resolve(processLink: FormFlowProcessLink, documentId: UUID?): FormFlowDefinition {
        return resolve(
            findProcessDefinition(processLink.processDefinitionId),
            processLink.formFlowDefinitionKey,
            documentId,
        )
    }

    fun findProcessDefinition(processDefinitionId: String): OperatonProcessDefinition {
        return runWithoutAuthorization {
            repositoryService.findProcessDefinitionById(processDefinitionId)
        } ?: throw IllegalStateException("Process definition '$processDefinitionId' not found")
    }

    /**
     * A form flow definition is owned by a blueprint - either a case definition or a building block
     * definition - and `process_link.form_flow_definition_key` records only the key, so the blueprint has
     * to be derived. Three sources can supply one, tried in descending order of coverage:
     *
     * - the blueprint encoded in the process definition's version tag. It is authoritative when present
     *   and the only source that covers `BB:` blueprints as well as `CD:` ones, but it is absent on
     *   process definitions deployed before 13;
     * - the case document, which always carries the blueprint that owns the case. This covers process
     *   instances started before the 12 -> 13 upgrade: they keep executing the pre-upgrade process
     *   definition, which has no version tag and no link row of its own;
     * - the `process_definition_case_definition` link row, which only ever holds `CD:` blueprints because
     *   [com.ritense.valtimo.service.OperatonProcessService] is its only writer.
     *
     * The document is also the only source that can disambiguate a process definition shared by several
     * case types. The upgrade turns one legacy form flow key into one definition per case definition, so
     * from 13 on the key alone no longer identifies a definition - which is why there is no key-only
     * fallback here.
     */
    fun resolve(
        processDefinition: OperatonProcessDefinition,
        formFlowDefinitionKey: String,
        documentId: UUID? = null,
    ): FormFlowDefinition {
        val blueprintId = processDefinition.getBlueprintId()
            ?: documentId?.let { findBlueprintIdByDocumentId(it) }
            ?: processDefinitionCaseDefinitionService
                .findByProcessDefinitionIdOrNull(ProcessDefinitionId(processDefinition.id))
                ?.id?.caseDefinitionId

        return blueprintId?.let { formFlowService.findDefinitionOrNull(formFlowDefinitionKey, it) }
            ?: throw IllegalStateException(
                "FormFlow definition '$formFlowDefinitionKey' not found for process definition " +
                        "'${processDefinition.id}' and blueprint '${blueprintId ?: "unknown"}'"
            )
    }

    private fun findBlueprintIdByDocumentId(documentId: UUID): BlueprintId? {
        return runWithoutAuthorization {
            documentService.findBy(JsonSchemaDocumentId.existingId(documentId))
        }.orElse(null)?.definitionId()?.asBlueprintId()
    }
}
