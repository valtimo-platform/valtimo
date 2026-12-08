/*
 * Copyright 2015-2024 Ritense BV, the Netherlands.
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

package com.ritense.objectenapi.service

import tools.jackson.databind.JsonNode
import com.ritense.valtimo.contract.json.asTextLenient
import tools.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.logging.withLoggingContext
import com.ritense.processdocument.domain.impl.OperatonProcessInstanceId
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.valueresolver.ValueResolverFactory
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.DOCUMENT_ID
import io.github.oshai.kotlinlogging.KotlinLogging
import org.operaton.bpm.engine.delegate.VariableScope
import java.util.UUID
import java.util.function.Function

class ZaakObjectValueResolverFactory(
    private val zaakObjectService: ZaakObjectService,
    private val objectMapper: ObjectMapper,
    private val processDocumentService: ProcessDocumentService,
) : ValueResolverFactory {

    override fun supportedPrefix(): String {
        return ZaakObjectConstants.ZAAKOBJECT_PREFIX
    }

    // Groups per document. Fetching stays per requestedValue — each names its own objecttype.
    override fun resolverCacheKey(properties: Map<String, Any>): Any? {
        return properties[DOCUMENT_ID]?.toString()
    }

    override fun createResolver(
        processInstanceId: String,
        variableScope: VariableScope
    ): Function<String, Any?> {
        return Function { requestedValue ->
            logger.debug { "Requested zaak object value '$requestedValue' for process $processInstanceId" }
            val documentId = processDocumentService.getDocumentId(OperatonProcessInstanceId(processInstanceId), variableScope).toString()
            getZaakData(requestedValue, documentId)
        }
    }

    override fun createResolver(documentId: String): Function<String, Any?> {
        return Function { requestedValue ->
            logger.debug { "Requested zaak object value '$requestedValue' for document $documentId" }
            getZaakData(requestedValue, documentId)
        }
    }

    override fun handleValues(
        processInstanceId: String,
        variableScope: VariableScope?,
        values: Map<String, Any?>
    ) {
        throw UnsupportedOperationException("Zaak object value resolver does not support setting values")
    }

    private fun getZaakData(requestedValue: String, documentId: String): Any? {
        return withLoggingContext(JsonSchemaDocument::class, documentId) {
            val requestedData = ZaakObjectDataResolver.RequestedData(requestedValue)
            val zaakObject = runWithoutAuthorization {
                zaakObjectService.getZaakObjectOfTypeByName(UUID.fromString(documentId), requestedData.objectType)
            }
            val dataAsJsonNode = objectMapper.valueToTree<JsonNode>(zaakObject.record.data)
            val node = dataAsJsonNode.at(requestedData.path)
            return@withLoggingContext if (node == null || node.isMissingNode || node.isNull) {
                null
            } else if (node.isValueNode || node.isArray || node.isObject) {
                objectMapper.treeToValue(node, Object::class.java)
            } else {
                node.asTextLenient()
            }
        }
    }

    companion object {
        private val logger = KotlinLogging.logger {}
    }
}
