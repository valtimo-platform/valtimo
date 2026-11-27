/*
 * Copyright 2015-2025 Ritense BV, the Netherlands.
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

package com.ritense.widget.collection

import tools.jackson.databind.JsonNode
import com.ritense.valtimo.contract.json.longValueLenient
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.node.ArrayNode
import tools.jackson.module.kotlin.treeToValue
import com.jayway.jsonpath.Configuration
import com.jayway.jsonpath.JsonPath
import com.jayway.jsonpath.Option
import com.ritense.valtimo.contract.pageable.PageableHelper.withSize
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.NO_PAGE_SIZE
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.PAGEABLE
import com.ritense.valueresolver.ValueResolverService
import com.ritense.widget.WidgetDataProvider
import com.ritense.widget.exception.InvalidCollectionException
import com.ritense.widget.exception.InvalidCollectionNodeTypeException
import com.ritense.widget.page.ResolvedPage
import org.springframework.data.domain.Pageable

class CollectionWidgetDataProvider(
    private val objectMapper: ObjectMapper,
    private val valueResolverService: ValueResolverService,
) : WidgetDataProvider<CollectionWidget> {

    override fun supportedWidgetType() = CollectionWidget::class.java

    override fun getData(
        widget: CollectionWidget,
        properties: Map<String, Any>
    ): ResolvedPage<CollectionWidgetDataResult> {
        val pageSize = if (properties[NO_PAGE_SIZE] as Boolean? == true) widget.properties.defaultPageSize else null
        val pageable = (properties[PAGEABLE] as Pageable?).withSize(pageSize)

        val resolvedValues = valueResolverService.resolveValues(
            properties + mapOf(PAGEABLE to pageable),
            widget.getUnresolvedValues()
        )
        val exposedValues = widget.getExposedValues { path -> resolvedValues[path] }

        val collectionNode = objectMapper.valueToTree<JsonNode>(resolvedValues[widget.properties.collection])

        if (collectionNode.isNull) {
            return ResolvedPage(emptyList(), pageable, 0, exposedValues)
        }

        if (collectionNode.isArray) {
            val result = collectionNode
                .chunked(pageable.pageSize)
                .getOrElse(pageable.pageNumber, defaultValue = { _ -> listOf() })
            val content = toPageContent(widget, result)
            return ResolvedPage(
                content = content,
                resolved = exposedValues,
                pageable = pageable,
                total = collectionNode.size().toLong()
            )
        } else if (collectionNode["content"] is ArrayNode) {
            val result = collectionNode["content"] as ArrayNode
            val content = toPageContent(widget, result)
            val total = collectionNode["totalElements"]?.longValueLenient() ?: result.size().toLong()
            return ResolvedPage(
                content = content,
                resolved = exposedValues,
                pageable = pageable,
                total = total
            )
        } else {
            throw InvalidCollectionException()
        }
    }

    private fun toPageContent(
        widget: CollectionWidget,
        content: Iterable<JsonNode>,
    ): List<CollectionWidgetDataResult> {
        return content.onEachIndexed { index, node ->
            if (!node.isContainer) {
                throw InvalidCollectionNodeTypeException(index)
            }
        }.map { child ->
            CollectionWidgetDataResult(
                title = resolveValueRef(widget.properties.title.value, child),
                fields = widget.properties.fields.associate { column ->
                    column.key to resolveValueRef(column.value, child)
                }
            )
        }
    }

    private fun resolveValueRef(valueRef: String, child: JsonNode): Any? {
        return if (valueRef.startsWith("$")) {
            JSONPATH_CONTEXT.parse(child.toString()).read<Any>(valueRef)
        } else {
            val pointer = if (valueRef.startsWith("/")) valueRef else "/$valueRef"
            val valueNode = child.at(pointer)

            if (valueNode.isValueNode && !valueNode.isNull) {
                objectMapper.treeToValue<Any?>(valueNode)
            } else {
                null
            }
        }
    }

    private companion object {
        val JSONPATH_CONTEXT =
            JsonPath.using(Configuration.defaultConfiguration().addOptions(Option.SUPPRESS_EXCEPTIONS))
    }
}

