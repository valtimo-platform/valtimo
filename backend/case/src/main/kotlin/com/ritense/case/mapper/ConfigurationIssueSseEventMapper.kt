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

package com.ritense.case.mapper

import com.ritense.case.event.ConfigurationIssueUpdated
import com.ritense.valtimo.contract.json.asTextLenient
import com.ritense.case.event.ConfigurationIssueUpdatedSseEvent
import com.ritense.inbox.ValtimoEvent
import com.ritense.valtimo.web.sse.domain.SseEventMapper
import com.ritense.valtimo.web.sse.event.BaseSseEvent

class ConfigurationIssueSseEventMapper : SseEventMapper {

    override fun map(event: ValtimoEvent): BaseSseEvent? {
        return when (event.type) {
            ConfigurationIssueUpdated.TYPE -> {
                val result = event.result as? tools.jackson.databind.node.ObjectNode
                val caseDefinitionKey = result?.get("caseDefinitionKey")?.asTextLenient()
                    ?: event.resultId
                    ?: return null
                val caseDefinitionVersionTag = result?.get("caseDefinitionVersionTag")?.asTextLenient()
                    ?: return null
                ConfigurationIssueUpdatedSseEvent(
                    caseDefinitionKey = caseDefinitionKey,
                    caseDefinitionVersionTag = caseDefinitionVersionTag
                )
            }
            else -> null
        }
    }
}
