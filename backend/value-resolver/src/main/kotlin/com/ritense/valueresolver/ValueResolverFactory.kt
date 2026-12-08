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

package com.ritense.valueresolver

import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.DOCUMENT_ID
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.PROCESS_INSTANCE_ID
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.VARIABLE_SCOPE
import com.ritense.valueresolver.exception.ValueResolverValidationException
import org.operaton.bpm.engine.delegate.VariableScope
import java.util.UUID
import java.util.function.Function

/**
 * A factory that creates a value resolver for a specific prefix.
 */
interface ValueResolverFactory {

    /**
     * Returns the requestedValue prefix that the resolver can handle.
     * For example, to resolve 'pv:someProperty', this method should return 'pv'
     *
     * @return The requestedValue prefix (for example: 'pv')
     */
    fun supportedPrefix(): String

    /**
     * This creates a requestedValue resolver within a certain context.
     * The returned resolver can be called multiple times within the same context for different requestedValues.
     *
     * We can use this strategy to limit the amount of calls to an external source, which is a performance benefit.
     *
     * The requestedValue argument of the returned resolver is already stripped of the prefix:
     * 'someProperty' will be passed as an argument when the original requestedValue was 'pv:someProperty'
     *
     * @param processInstanceId The Operaton processInstanceId these values belong to
     * @param variableScope An implementation of VariableScope. For instance: a TaskDelegate or DelegateExecution
     *
     * @return a resolver that handles one requestedValue at a time within the same context.
     */
    fun createResolver(processInstanceId: String, variableScope: VariableScope)
        : Function<String, Any?> = throw NotImplementedError()

    /**
     * This creates a property validator within a certain context.
     * The validator will throw and exception when the property is invalid
     * The returned validator can be called multiple times within the same context for different properties.
     *
     * We can use this strategy to limit the amount of calls to an external source, which is a performance benefit.
     *
     * The path argument of the returned resolver is already stripped of the prefix:
     * 'someProperty' will be passed as an argument when the original requestedValue was 'pv:someProperty'
     *
     * @param documentDefinitionName The name of the document-definition that these properties belong to
     *
     * @return a resolver that handles one requestedValue at a time within the same context.
     */
    @Throws(ValueResolverValidationException::class)
    fun createValidator(documentDefinitionName: String)
        : Function<String, Unit> = Function { }

    /**
     * Same as [createValidator], but validates against a specific case definition version.
     *
     * @param caseDefinitionId The case definition version that these properties belong to
     */
    @Throws(ValueResolverValidationException::class)
    fun createValidator(caseDefinitionId: CaseDefinitionId)
        : Function<String, Unit> = createValidator(caseDefinitionId.key)

    /**
     * This creates a requestedValue resolver within a certain context.
     * The returned resolver can be called multiple times within the same context for different requestedValues.
     *
     * We can use this strategy to limit the amount of calls to an external source, which is a performance benefit.
     *
     * The requestedValue argument of the returned resolver is already stripped of the prefix:
     * 'someProperty' will be passed as an argument when the original requestedValue was 'pv:someProperty'
     *
     * @param documentId The documentId these values belong to
     *
     * @return a resolver that handles one requestedValue at a time within the same context.
     */
    fun createResolver(documentId: String)
        : Function<String, Any?> = throw NotImplementedError()

    /**
     * This creates a requestedValue resolver within a certain context.
     * The returned resolver can be called multiple times within the same context for different requestedValues.
     *
     * We can use this strategy to limit the amount of calls to an external source, which is a performance benefit.
     *
     * The requestedValue argument of the returned resolver is already stripped of the prefix:
     * 'someProperty' will be passed as an argument when the original requestedValue was 'pv:someProperty'
     *
     * @param properties A map containing additional details about the value that needs to be resolved.
     *
     * @return a resolver that handles one requestedValue at a time within the same context.
     */
    fun createResolver(properties: Map<String, Any>): Function<String, Any?> {
        val documentId = properties[DOCUMENT_ID]?.toString()
        if (documentId != null) {
            return createResolver(documentId)
        }

        val processInstanceId = properties[PROCESS_INSTANCE_ID] as String?
        val variableScope = properties[VARIABLE_SCOPE] as VariableScope?
        if (processInstanceId != null && variableScope != null) {
            return createResolver(processInstanceId, variableScope)
        }

        throw NotImplementedError()
    }

    /**
     * Identity of the external context this resolver depends on. Equal keys share one resolver in a
     * [ValueResolverCache] scope, so the fetch happens once. Null opts out: callers then assume this
     * factory may fetch on every resolve, and bundle nothing.
     *
     * Needs value-based [Any.equals] and [Any.toString] — the toString is hashed into a widget's
     * data group id, which must match across requests and instances. Strings, data classes and lists
     * of those are safe; a plain class is not.
     *
     * @param properties A map containing additional details about the value that needs to be resolved.
     */
    fun resolverCacheKey(properties: Map<String, Any>): Any? = null

    /**
     * @param processInstanceId The Operaton processInstanceId these values belong to
     * @param variableScope An implementation of VariableScope.
     * @param values The values to handle. i.e. mapOf(doc:add:/firstname to John)
     */
    fun handleValues(processInstanceId: String, variableScope: VariableScope?, values: Map<String, Any?>) {
        throw NotImplementedError()
    }

    /**
     * Handle values for a case where a process is not relevant or present in the current context.
     *
     * @param documentId The id of the document these values belong to
     * @param values The values to handle. i.e. mapOf(doc:add:/firstname to John)
     */
    fun handleValues(documentId: UUID, values: Map<String, Any?>) {
        //empty default method for backwards compatibility
    }

    /**
     * Processes and transforms values for use externally. This is used when case or process don't exist yet. For example
     * when creating a new case.
     *
     * @param values The values to handle. i.e. mapOf(doc:add:/firstname to John)
     */
    @Deprecated(
        message = "Replaced by preProcessValuesForNewDocument(values, documentDefinitionName), which lets resolvers " +
            "make schema-aware decisions such as how to write 'null' values.",
        replaceWith = ReplaceWith("preProcessValuesForNewDocument(values, documentDefinitionName)")
    )
    fun preProcessValuesForNewCase(values: Map<String, Any?>): Any {
        return values
    }

    @Suppress("DEPRECATION")
    fun preProcessValuesForNewDocument(values: Map<String, Any?>, documentDefinitionName: String): Any {
        return preProcessValuesForNewCase(values)
    }

    /**
     * Like [preProcessValuesForNewDocument] by name, but for the document definition of exactly [blueprintId]
     * (key and version), such as a specific building block version that is not the newest.
     */
    fun preProcessValuesForNewDocument(values: Map<String, Any?>, blueprintId: BlueprintId): Any {
        return preProcessValuesForNewDocument(values, blueprintId.getIdKey())
    }

    fun getResolvableKeyOptions(caseDefinitionId: CaseDefinitionId): List<ValueResolverOption> {
        return emptyList()
    }

    fun getResolvableKeyOptions(caseDefinitionKey: String): List<ValueResolverOption> {
        return emptyList()
    }

    fun getResolvableKeyOptions(blueprintId: BlueprintId): List<ValueResolverOption> {
        return emptyList()
    }

    fun createFieldList(paths: List<String>): List<ValueResolverOption> {
        val prefix = supportedPrefix()
        return paths.map { ValueResolverOption("$prefix:$it", ValueResolverOptionType.FIELD) }
    }
}
