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

package com.ritense.processdocument.resolver

import tools.jackson.core.JsonPointer
import com.ritense.valtimo.contract.json.asTextLenient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.node.NullNode
import tools.jackson.databind.node.ObjectNode
import com.jayway.jsonpath.InvalidPathException
import com.jayway.jsonpath.JsonPath
import com.jayway.jsonpath.PathNotFoundException
import com.jayway.jsonpath.internal.path.PathCompiler
import com.ritense.authorization.AuthorizationContext
import com.ritense.document.config.DocumentProperties
import com.ritense.document.domain.Document
import com.ritense.document.domain.NullWriteStrategy
import com.ritense.document.domain.collectValueResolverOptions
import com.ritense.document.domain.determineNullWriteStrategy
import com.ritense.document.domain.impl.JsonDocumentContent
import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinition
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.document.domain.impl.request.ModifyDocumentRequest
import com.ritense.document.domain.patch.JsonPatchFilterFlag.allowRemovalOperations
import com.ritense.document.domain.patch.JsonPatchFilterFlag.defaultPatchFlags
import com.ritense.document.domain.patch.JsonPatchService
import com.ritense.document.exception.ModifyDocumentException
import com.ritense.document.exception.UnknownDocumentDefinitionException
import com.ritense.document.service.DocumentService
import com.ritense.document.service.impl.JsonSchemaDocumentDefinitionService
import com.ritense.processdocument.domain.impl.OperatonProcessInstanceId
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.contract.json.patch.JsonPatch
import com.ritense.valtimo.contract.json.patch.JsonPatchBuilder
import com.ritense.valueresolver.ValueResolverFactory
import com.ritense.valueresolver.ValueResolverOption
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.DOCUMENT_ID
import com.ritense.valueresolver.exception.ValueResolverValidationException
import org.everit.json.schema.Schema
import org.operaton.bpm.engine.delegate.VariableScope
import org.springframework.dao.OptimisticLockingFailureException
import java.util.UUID
import java.util.function.Function
import kotlin.random.Random

/**
 * This resolver can resolve requestedValues against the Document JSON content
 *
 * The value of the requestedValue should be in the format doc:some.json.path
 */
class CaseDocumentJsonValueResolverFactory(
    private val processDocumentService: ProcessDocumentService,
    private val documentService: DocumentService,
    private val documentDefinitionService: JsonSchemaDocumentDefinitionService,
    private val objectMapper: ObjectMapper,
    private val documentProperties: DocumentProperties,
) : ValueResolverFactory {

    override fun supportedPrefix(): String {
        return PREFIX
    }

    override fun resolverCacheKey(properties: Map<String, Any>): Any? {
        return properties[DOCUMENT_ID]?.toString()
    }

    override fun createResolver(
        processInstanceId: String,
        variableScope: VariableScope
    ): Function<String, Any?> {
        val document = processDocumentService.getDocument(OperatonProcessInstanceId(processInstanceId), variableScope)
        return createResolver(document)
    }

    override fun createValidator(documentDefinitionName: String): Function<String, Unit> {
        val documentDefinition = documentDefinitionService.findActiveByName(documentDefinitionName)
            .orElseThrow { UnknownDocumentDefinitionException(documentDefinitionName) }

        return createValidator(documentDefinition)
    }

    override fun createValidator(caseDefinitionId: CaseDefinitionId): Function<String, Unit> {
        val documentDefinition = documentDefinitionService.findByBlueprintId(caseDefinitionId)
            .orElseThrow { UnknownDocumentDefinitionException(caseDefinitionId.key) }

        return createValidator(documentDefinition)
    }

    private fun createValidator(documentDefinition: JsonSchemaDocumentDefinition): Function<String, Unit> {
        return Function { requestedValue ->
            if (isJsonPointer(requestedValue)) {
                validateJsonPointer(documentDefinition, requestedValue)
            } else {
                validateJsonPath(documentDefinition, requestedValue)
            }
        }
    }

    override fun createResolver(documentId: String): Function<String, Any?> {
        return createResolver(
            AuthorizationContext.runWithoutAuthorization { documentService.get(documentId) }
        )
    }

    override fun handleValues(
        processInstanceId: String,
        variableScope: VariableScope?,
        values: Map<String, Any?>
    ) {
        if (documentProperties.locking.valueResolver.isPessimisticEnabled) {
            handleValuesWithAtomicUpdate(processInstanceId, variableScope, values)
        } else {
            handleValuesWithOptimisticRetry(processInstanceId, variableScope, values)
        }
    }

    private fun handleValuesWithAtomicUpdate(
        processInstanceId: String,
        variableScope: VariableScope?,
        values: Map<String, Any?>
    ) {
        val documentId = AuthorizationContext.runWithoutAuthorization {
            processDocumentService.getDocumentId(OperatonProcessInstanceId(processInstanceId), variableScope)
        }

        AuthorizationContext.runWithoutAuthorization {
            documentService.modifyDocumentAtomic(documentId) { lockedDocument ->
                val jsonSchemaDoc = lockedDocument as JsonSchemaDocument
                val documentDefinition = documentDefinitionService.findBy(jsonSchemaDoc.definitionId()).orElseThrow()
                val documentContent = lockedDocument.content().asJson()
                val removals = buildJsonPatch(documentContent, values) { documentDefinition.schema.schema }

                val modifiedContent = JsonDocumentContent.build(
                    jsonSchemaDoc.content().asJson(),
                    documentContent,
                    removals,
                )
                val result = jsonSchemaDoc.applyModifiedContent(modifiedContent, documentDefinition)
                result.resultingDocument().orElseThrow()
            }
        }
    }

    private fun handleValuesWithOptimisticRetry(
        processInstanceId: String,
        variableScope: VariableScope?,
        values: Map<String, Any?>
    ) {
        var attempt = 0
        val maxAttempts = 3

        while (attempt < maxAttempts) {
            try {
                val document = AuthorizationContext.runWithoutAuthorization {
                    processDocumentService.getDocument(OperatonProcessInstanceId(processInstanceId), variableScope)
                }
                val documentContent = document.content().asJson()
                val removals = buildJsonPatch(documentContent, values) { getSchema(document) }

                //TODO: PBAC MODIFY check
                modifyDocumentAllowingRemovals(document, documentContent, removals)
                return // Success, exit retry loop
            } catch (exception: ModifyDocumentException) {
                val cause = exception.cause
                if (cause is OptimisticLockingFailureException && attempt < maxAttempts - 1) {
                    attempt++
                    val delayMs = (50 * (1 shl attempt)) + Random.nextInt(50) // Exponential backoff with jitter
                    Thread.sleep(delayMs.toLong())
                } else {
                    throw RuntimeException(
                        "Failed to handle values for processInstance '$processInstanceId'. Values: ${values}. Attempts: ${attempt + 1}",
                        exception
                    )
                }
            }
        }
    }

    override fun handleValues(documentId: UUID, values: Map<String, Any?>) {
        if (documentProperties.locking.valueResolver.isPessimisticEnabled) {
            handleValuesWithAtomicUpdate(documentId, values)
        } else {
            handleValuesWithOptimisticRetry(documentId, values)
        }
    }

    private fun handleValuesWithAtomicUpdate(documentId: UUID, values: Map<String, Any?>) {
        AuthorizationContext.runWithoutAuthorization {
            documentService.modifyDocumentAtomic(JsonSchemaDocumentId.existingId(documentId)) { lockedDocument ->
                // Return the document with modified content
                val jsonSchemaDoc = lockedDocument as JsonSchemaDocument
                val documentDefinition = documentDefinitionService.findBy(jsonSchemaDoc.definitionId()).orElseThrow()
                val documentContent = lockedDocument.content().asJson()
                val removals = buildJsonPatch(documentContent, values) { documentDefinition.schema.schema }

                val modifiedContent = JsonDocumentContent.build(
                    jsonSchemaDoc.content().asJson(),
                    documentContent,
                    removals,
                )
                val result = jsonSchemaDoc.applyModifiedContent(modifiedContent, documentDefinition)
                result.resultingDocument().orElseThrow()
            }
        }
    }

    private fun handleValuesWithOptimisticRetry(documentId: UUID, values: Map<String, Any?>) {
        var attempt = 0
        val maxAttempts = 3

        while (attempt < maxAttempts) {
            try {
                val document = AuthorizationContext.runWithoutAuthorization { documentService.get(documentId.toString()) }
                val documentContent = document.content().asJson()
                val removals = buildJsonPatch(documentContent, values) { getSchema(document) }

                modifyDocumentAllowingRemovals(document, documentContent, removals)
                return // Success, exit retry loop
            } catch (exception: ModifyDocumentException) {
                val cause = exception.cause
                if (cause is OptimisticLockingFailureException && attempt < maxAttempts - 1) {
                    attempt++
                    val delayMs = (50 * (1 shl attempt)) + Random.nextInt(50) // Exponential backoff with jitter
                    Thread.sleep(delayMs.toLong())
                } else {
                    throw RuntimeException(
                        "Failed to handle values for document '$documentId'. Values: ${values}. Attempts: ${attempt + 1}",
                        exception
                    )
                }
            }
        }
    }

    @Deprecated("Replaced by preProcessValuesForNewDocument", level = DeprecationLevel.WARNING)
    override fun preProcessValuesForNewCase(values: Map<String, Any?>): ObjectNode {
        val emptyDocumentContent = objectMapper.createObjectNode()
        buildJsonPatch(emptyDocumentContent, values)
        return emptyDocumentContent
    }

    override fun preProcessValuesForNewDocument(values: Map<String, Any?>, documentDefinitionName: String): ObjectNode {
        val emptyDocumentContent = objectMapper.createObjectNode()
        val definition = AuthorizationContext.runWithoutAuthorization {
            documentDefinitionService.findActiveByName(documentDefinitionName).orElse(null)
        }
        buildJsonPatch(emptyDocumentContent, values) { definition?.schema?.schema }
        return emptyDocumentContent
    }

    override fun preProcessValuesForNewDocument(values: Map<String, Any?>, blueprintId: BlueprintId): ObjectNode {
        val emptyDocumentContent = objectMapper.createObjectNode()
        // The newest version by name may have another schema than the version that is about to be created.
        val definition = AuthorizationContext.runWithoutAuthorization {
            documentDefinitionService.findByBlueprintId(blueprintId).orElse(null)
        }
        buildJsonPatch(emptyDocumentContent, values) { definition?.schema?.schema }
        return emptyDocumentContent
    }

    override fun getResolvableKeyOptions(caseDefinitionId: CaseDefinitionId): List<ValueResolverOption> {
        val documentDefinition = documentDefinitionService.findByBlueprintId(caseDefinitionId).orElseThrow()
        return documentDefinition.schema.schema.collectValueResolverOptions("$PREFIX:")
    }

    override fun getResolvableKeyOptions(caseDefinitionKey: String): List<ValueResolverOption> {
        val documentDefinition = documentDefinitionService.findActiveByName(caseDefinitionKey).orElseThrow()
        return documentDefinition.schema.schema.collectValueResolverOptions("$PREFIX:")
    }

    override fun getResolvableKeyOptions(blueprintId: BlueprintId): List<ValueResolverOption> {
        val documentDefinition = documentDefinitionService.findByBlueprintId(blueprintId).orElseThrow()
        return documentDefinition.schema.schema.collectValueResolverOptions("$PREFIX:")
    }

    private fun buildJsonPatch(
        jsonNode: JsonNode,
        values: Map<String, Any?>,
        schemaSupplier: () -> Schema? = { null }
    ): JsonPatch? {
        val nullStrategies = determineNullWriteStrategies(values, schemaSupplier)
        // Removals replay against the stored document, so only what exists there qualifies.
        val original = jsonNode.deepCopy()
        val removals = JsonPatchBuilder()
        var removed = false
        values.forEach { (key, value) ->
            val jsonPointer = toJsonPointer(key.substringAfter(":"))
            val jsonPatchBuilder = JsonPatchBuilder()
            val isRemoval = when {
                value != null -> {
                    jsonPatchBuilder.addJsonNodeValue(jsonNode, jsonPointer, toValueNode(value))
                    false
                }

                nullStrategies[key] == NullWriteStrategy.REMOVE -> {
                    val exists = !jsonNode.at(jsonPointer).isMissingNode
                    if (exists) {
                        jsonPatchBuilder.remove(jsonPointer)
                    }
                    exists
                }

                else -> {
                    jsonPatchBuilder.addJsonNodeValue(jsonNode, jsonPointer, NullNode.instance)
                    false
                }
            }
            val flags = if (isRemoval) allowRemovalOperations() else defaultPatchFlags()
            JsonPatchService.apply(jsonPatchBuilder.build(), jsonNode, flags)
            if (isRemoval && !original.at(jsonPointer).isMissingNode) {
                removals.remove(jsonPointer)
                removed = true
            }
        }
        return if (removed) removals.build() else null
    }

    /** Removals travel again as a pre-patch: `build` re-diffs and filters object-property removals out, so [NullWriteStrategy.REMOVE] would never reach the document. The filter stays — it stops a partial update deleting what it omits. */
    private fun modifyDocumentAllowingRemovals(document: Document, content: JsonNode, removals: JsonPatch?) {
        // Only a removal needs the detour; everything else keeps the ordinary write.
        if (removals == null) {
            AuthorizationContext.runWithoutAuthorization { documentService.modifyDocument(document, content) }
            return
        }
        val request = ModifyDocumentRequest.create(document, content).withJsonPatch(removals)
        val result = AuthorizationContext.runWithoutAuthorization { documentService.modifyDocument(request) }
        if (result.errors().isNotEmpty()) {
            throw ModifyDocumentException(result.errors())
        }
    }

    private fun determineNullWriteStrategies(
        values: Map<String, Any?>,
        schemaSupplier: () -> Schema?
    ): Map<String, NullWriteStrategy> {
        val schema by lazy(schemaSupplier)
        val strategies = values.filterValues { it == null }
            .mapValues { (key, _) ->
                schema?.determineNullWriteStrategy(toJsonPointer(key.substringAfter(":")).toString())
                    ?: NullWriteStrategy.WRITE_NULL
            }
        val refused = strategies.filterValues { it == NullWriteStrategy.NOT_ALLOWED }.keys
        if (refused.isNotEmpty()) {
            throw ValueResolverValidationException(
                "Cannot write 'null' to ${refused.joinToString { "'$it'" }}: the document schema requires the " +
                    "property, so it can neither be set to null nor removed."
            )
        }
        return strategies
    }

    private fun getSchema(document: Document): Schema {
        val jsonSchemaDocument = document as JsonSchemaDocument
        return documentDefinitionService.findBy(jsonSchemaDocument.definitionId()).orElseThrow().schema.schema
    }

    private fun toJsonPointer(path: String): JsonPointer {
        var newPath: String = path
        if (!path.startsWith('/')) {
            newPath = "/${path}"
        }
        return JsonPointer.valueOf(newPath.replace('.', '/'))
    }

    private fun validateJsonPointer(documentDefinition: JsonSchemaDocumentDefinition, jsonPointer: String) {
        if (!documentDefinition.schema.schema.definesProperty(jsonPointer)) {
            throw ValueResolverValidationException(
                "JsonPointer '$jsonPointer' doesn't point to any property inside document definition '${documentDefinition.id?.name()}'"
            )
        }
    }

    private fun validateJsonPath(documentDefinition: JsonSchemaDocumentDefinition, jsonPathPostfix: String) {
        val jsonPath = "$.$jsonPathPostfix"
        try {
            PathCompiler.compile(jsonPath)
        } catch (e: InvalidPathException) {
            throw ValueResolverValidationException(
                "Failed to compile JsonPath '$jsonPath' for document definition '${documentDefinition.id?.name()}'",
                e
            )
        }
        if (!documentDefinitionService.isValidJsonPath(documentDefinition, jsonPath)) {
            throw ValueResolverValidationException(
                "JsonPath '$jsonPath' doesn't point to any property inside document definition '${documentDefinition.id?.name()}'"
            )
        }
    }

    private fun createResolver(document: Document): Function<String, Any?> {
        return Function { requestedValue ->
            if (isJsonPointer(requestedValue)) {
                resolveForJsonPointer(document, requestedValue)
            } else {
                resolveForJsonPath(document, requestedValue)
            }
        }
    }

    private fun isJsonPointer(path: String) = path.startsWith("/")

    private fun resolveForJsonPointer(document: Document, jsonPointer: String): Any? {
        val node = document.content().getValueBy(JsonPointer.valueOf(jsonPointer)).orElse(null)
        return if (node == null || node.isMissingNode || node.isNull) {
            null
        } else if (node.isValueNode || node.isArray || node.isObject) {
            objectMapper.treeToValue(node, Object::class.java)
        } else {
            node.asTextLenient()
        }
    }

    private fun resolveForJsonPath(document: Document, jsonPathPostfix: String): Any? {
        return try {
            JsonPath.read<Any?>(document.content().asJson().toString(), "$.$jsonPathPostfix")
        } catch (ignore: PathNotFoundException) {
            null
        }
    }

    private fun toValueNode(value: Any): JsonNode {
        return objectMapper.valueToTree(value)
    }

    companion object {
        const val PREFIX = "doc"
    }

}
