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

package com.ritense.zakenapi.link

import com.ritense.documentenapi.owner.CaseDocumentsOwner
import com.ritense.documentenapi.owner.CaseDocumentsOwnerResolver
import com.ritense.zakenapi.ZaakUrlProvider
import java.util.UUID

/** The zaak of a case: the first owner of its documents (see [CaseDocumentsOwnerResolver]). */
class ZaakCaseDocumentsOwnerResolver(
    private val zaakUrlProvider: ZaakUrlProvider,
) : CaseDocumentsOwnerResolver {
    override fun resolve(caseDocumentId: UUID): CaseDocumentsOwner? = try {
        CaseDocumentsOwner(zaakUrlProvider.getZaakUrl(caseDocumentId), CaseDocumentsOwner.Kind.ZAAK)
    } catch (e: ZaakInstanceLinkNotFoundException) {
        null
    }
}
