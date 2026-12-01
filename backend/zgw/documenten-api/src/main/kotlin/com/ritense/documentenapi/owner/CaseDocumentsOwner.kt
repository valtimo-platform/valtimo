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

package com.ritense.documentenapi.owner

import java.net.URI
import java.util.UUID

/**
 * What the documents of a case are linked to in the Documenten API: the case's zaak, or an
 * object the case definition names (e.g. a plan in a register). The case's documents are the
 * informatieobjecten with an objectinformatieobject for [url].
 */
data class CaseDocumentsOwner(
    val url: URI,
    val kind: Kind,
    /** The objectType of the objectinformatieobjecten; null for a zaak. */
    val objectType: String? = null,
) {
    enum class Kind { ZAAK, OBJECT }
}

/**
 * Resolves the [CaseDocumentsOwner] of a case. Resolvers are asked in their order; the first
 * answer wins, so a case with a zaak keeps its zaak as owner.
 */
interface CaseDocumentsOwnerResolver {
    /** The owner of the documents of case [caseDocumentId]; null when this resolver knows none. */
    fun resolve(caseDocumentId: UUID): CaseDocumentsOwner?
}

/** The owner of case [caseDocumentId] according to the first resolver that knows one. */
fun List<CaseDocumentsOwnerResolver>.resolveOwner(caseDocumentId: UUID): CaseDocumentsOwner? =
    asSequence().mapNotNull { it.resolve(caseDocumentId) }.firstOrNull()
