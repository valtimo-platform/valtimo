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

package com.ritense.catalogiapi.service

import com.ritense.valtimo.contract.case_.CaseDefinitionId
import java.net.URI

/**
 * The informatieobjecttypen of a case definition without a zaaktype, e.g. one whose documents
 * are linked to an object instead of a zaak. [CatalogiService] asks these only when the case
 * definition has no zaaktype link.
 */
interface InformatieobjecttypeUrlsProvider {
    fun getInformatieobjecttypeUrls(caseDefinitionId: CaseDefinitionId): List<URI>
}
