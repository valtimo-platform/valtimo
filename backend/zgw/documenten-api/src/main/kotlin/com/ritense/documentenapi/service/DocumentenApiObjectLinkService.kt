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

package com.ritense.documentenapi.service

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.document.service.DocumentService
import com.ritense.documentenapi.domain.DocumentenApiObjectLink
import com.ritense.documentenapi.owner.CaseDocumentsOwner
import com.ritense.documentenapi.repository.DocumentenApiObjectLinkRepository
import com.ritense.valueresolver.ValueResolverService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.transaction.annotation.Transactional
import java.net.URI
import java.util.UUID
import kotlin.jvm.optionals.getOrNull

/**
 * The object links of case definitions ([DocumentenApiObjectLink]): which object the documents
 * of their cases are linked to in the Documenten API.
 */
@Transactional
class DocumentenApiObjectLinkService(
    private val repository: DocumentenApiObjectLinkRepository,
    private val documentService: DocumentService,
    private val valueResolverService: ValueResolverService,
) {

    @Transactional(readOnly = true)
    fun get(caseDefinitionName: String): DocumentenApiObjectLink? =
        repository.findById(caseDefinitionName).getOrNull()

    fun save(objectLink: DocumentenApiObjectLink): DocumentenApiObjectLink {
        require(objectLink.objectUrl.isNotBlank()) { "The object URL expression of an object link is required" }
        require(OBJECT_TYPE.matches(objectLink.objectType)) {
            "Object type '${objectLink.objectType}' does not match ${OBJECT_TYPE.pattern}"
        }
        logger.info { "Saving the Documenten API object link of case definition '${objectLink.caseDefinitionName}'" }
        return repository.save(objectLink)
    }

    fun delete(caseDefinitionName: String) {
        if (repository.existsById(caseDefinitionName)) {
            logger.info { "Deleting the Documenten API object link of case definition '$caseDefinitionName'" }
            repository.deleteById(caseDefinitionName)
        }
    }

    /**
     * The object the documents of case [caseDocumentId] are linked to: the object link of its case
     * definition, with its object URL expression resolved for the case. Null when the case
     * definition has no object link or the expression resolves to nothing.
     */
    @Transactional(readOnly = true)
    fun resolveObject(caseDocumentId: UUID): CaseDocumentsOwner? {
        val caseDefinitionName = runWithoutAuthorization {
            documentService.get(caseDocumentId.toString()).definitionId().name()
        }
        val objectLink = get(caseDefinitionName) ?: return null
        val objectUrl = runWithoutAuthorization {
            valueResolverService.resolveValues(caseDocumentId.toString(), listOf(objectLink.objectUrl))
        }[objectLink.objectUrl]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        if (objectUrl == null) {
            logger.debug { "Object link '${objectLink.objectUrl}' resolves to nothing for case '$caseDocumentId'" }
            return null
        }
        return CaseDocumentsOwner(URI(objectUrl), CaseDocumentsOwner.Kind.OBJECT, objectLink.objectType)
    }

    /** The informatieobjecttypen of the object link of [caseDefinitionName]; empty without one. */
    @Transactional(readOnly = true)
    fun getInformatieobjecttypen(caseDefinitionName: String): List<URI> =
        get(caseDefinitionName)?.informatieobjecttypen.orEmpty().map { URI(it) }

    companion object {
        private val logger = KotlinLogging.logger {}

        /** The objectType format of objectinformatieobjecten (lowercase words joined by hyphens). */
        val OBJECT_TYPE = Regex("""^[a-z0-9]+(-[a-z0-9]+)*$""")
    }
}
