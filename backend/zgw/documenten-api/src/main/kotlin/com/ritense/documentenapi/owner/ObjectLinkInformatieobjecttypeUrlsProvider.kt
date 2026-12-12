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

import com.ritense.catalogiapi.service.InformatieobjecttypeUrlsProvider
import com.ritense.documentenapi.service.DocumentenApiObjectLinkService
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import java.net.URI

/** The informatieobjecttypen of the object link of a case definition without a zaaktype. */
class ObjectLinkInformatieobjecttypeUrlsProvider(
    private val objectLinkService: DocumentenApiObjectLinkService,
) : InformatieobjecttypeUrlsProvider {
    override fun getInformatieobjecttypeUrls(caseDefinitionId: CaseDefinitionId): List<URI> =
        objectLinkService.getInformatieobjecttypen(caseDefinitionId.key)
}
