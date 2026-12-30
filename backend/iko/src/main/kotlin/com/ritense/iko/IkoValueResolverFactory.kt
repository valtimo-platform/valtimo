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

package com.ritense.iko

import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.treeToValue
import com.ritense.case_.service.CaseWidgetService
import com.ritense.case_.widget.collection.CollectionCaseWidgetDto
import com.ritense.case_.widget.interactivetable.InteractiveTableCaseWidgetDto
import com.ritense.case_.widget.table.TableCaseWidgetDto
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.iko.IkoServerRepository.Companion.AGGREGATED_DATA_PROFILE_NAME
import com.ritense.iko.IkoServerRepository.Companion.IKO_SERVER_URL
import com.ritense.iko.dto.ContainerParam
import com.ritense.iko.repository.IkoRepositoryConfigRepository
import com.ritense.iko.repository.IkoRepositoryConfigSpecificationHelper.Companion.all
import com.ritense.iko.service.IkoTabService
import com.ritense.iko.service.IkoWidgetService
import com.ritense.valueresolver.ValueResolverFactory
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.CASE_WIDGET_CONTEXT
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.DOCUMENT_ID
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.ID
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.IKO_ADP
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.IKO_VIEW_KEY
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.PAGEABLE
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.PROCESS_INSTANCE_ID
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.TAB_KEY
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.VARIABLE_SCOPE
import com.ritense.valueresolver.ValueResolverPropertyKey.Companion.WIDGET_KEY
import com.ritense.widget.collection.CollectionWidget
import com.ritense.widget.interactivetable.InteractiveTableWidget
import com.ritense.widget.table.TableWidget
import java.util.function.Function
import org.operaton.bpm.engine.delegate.VariableScope
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import kotlin.jvm.optionals.getOrNull

class IkoValueResolverFactory(
    private val ikoTabService: IkoTabService,
    private val objectMapper: ObjectMapper,
    private val ikoWidgetService: IkoWidgetService,
    private val caseWidgetService: CaseWidgetService,
    private val ikoServerRepository: IkoServerRepository,
    private val ikoRepositoryConfigRepository: IkoRepositoryConfigRepository,
) : ValueResolverFactory {

    override fun supportedPrefix(): String {
        return "iko"
    }

    override fun resolverCacheKey(properties: Map<String, Any>): Any? {
        val ikoViewKey = properties[IKO_VIEW_KEY]?.toString()
        if (ikoViewKey != null) {
            return listOf(
                "iko-view",
                ikoViewKey,
                ikoTabKey(properties),
                properties[ID]?.toString(),
                getContainerParams(properties),
            )
        }
        val adp = properties[IKO_ADP]?.toString() ?: return null
        return listOf(
            "iko-adp",
            adp,
            properties[IKO_SERVER_URL]?.toString(),
            properties[ID]?.toString(),
            getContainerParams(properties),
        )
    }

    override fun createResolver(documentId: String): Function<String, Any?> {
        return createResolver(mapOf(DOCUMENT_ID to documentId))
    }

    override fun createResolver(processInstanceId: String, variableScope: VariableScope): Function<String, Any?> {
        return createResolver(mapOf(PROCESS_INSTANCE_ID to processInstanceId, VARIABLE_SCOPE to variableScope))
    }

    override fun createResolver(properties: Map<String, Any>): Function<String, Any?> {
        return getIkoViewDataById(properties)
            ?: getIkoAdpDataById(properties)
            ?: Function { null }
    }

    private fun getIkoViewDataById(properties: Map<String, Any>): Function<String, Any?>? {
        val ikoViewKey = properties[IKO_VIEW_KEY]?.toString() ?: return null
        val tabKey = ikoTabKey(properties)
        val id = properties[ID]?.toString() ?: return null
        val config = ikoTabService.getIkoTabConfig(ikoViewKey, tabKey)
        val data = ikoServerRepository.findById(
            config = config,
            id = id,
            containerParams = getContainerParams(properties)
        )
        return toValueFunction(data)
    }

    private fun getIkoAdpDataById(properties: Map<String, Any>): Function<String, Any?>? {
        val adp = properties[IKO_ADP]?.toString() ?: return null
        val id = properties[ID]?.toString() ?: return null
        val ikoServerUrl = properties[IKO_SERVER_URL]
            ?: ikoRepositoryConfigRepository.findOne(all()).getOrNull()?.properties?.get(IKO_SERVER_URL)
        val config = mutableMapOf<String, Any?>(AGGREGATED_DATA_PROFILE_NAME to adp)
        config[IKO_SERVER_URL] = ikoServerUrl
        val data = ikoServerRepository.findById(
            config = config,
            id = id,
            containerParams = getContainerParams(properties)
        )
        return toValueFunction(data)
    }

    private fun getContainerParams(properties: Map<String, Any>): List<ContainerParam> {
        val param = if (isCaseWidgetContext(properties)) {
            getCaseTableContainerParam(properties)
        } else {
            getIkoTableContainerParam(properties)
        }
        return listOfNotNull(param)
    }

    private fun isCaseWidgetContext(properties: Map<String, Any>): Boolean {
        return properties[CASE_WIDGET_CONTEXT] == true
    }

    // In a case widget TAB_KEY is the case tab, not an IKO tab
    private fun ikoTabKey(properties: Map<String, Any>): String? {
        return if (isCaseWidgetContext(properties)) null else properties[TAB_KEY]?.toString()
    }

    private fun getIkoTableContainerParam(properties: Map<String, Any>): ContainerParam? {
        val ikoViewKey = properties[IKO_VIEW_KEY]?.toString() ?: return null
        val tabKey = properties[TAB_KEY]?.toString() ?: return null
        val widgetKey = properties[WIDGET_KEY]?.toString() ?: return null
        val pageable = properties[PAGEABLE] as Pageable?
        return when (val widget = ikoWidgetService.getByKey(ikoViewKey, tabKey, widgetKey)) {
            is InteractiveTableWidget -> ContainerParam(
                containerId = widget.key,
                pageable = pageable ?: PageRequest.of(0, widget.properties.defaultPageSize),
                filters = widget.properties.filters
                    .flatMap { ContainerParam.fromFilter(it, properties[it.key]) }
                    .toMap()
            )

            is TableWidget -> ContainerParam(
                containerId = widget.key,
                pageable = pageable ?: PageRequest.of(0, widget.properties.defaultPageSize),
                filters = emptyMap()
            )

            is CollectionWidget -> ContainerParam(
                containerId = widget.key,
                pageable = pageable ?: PageRequest.of(0, widget.properties.defaultPageSize),
                filters = emptyMap()
            )

            else -> null
        }
    }

    private fun getCaseTableContainerParam(properties: Map<String, Any>): ContainerParam? {
        val documentId = properties[DOCUMENT_ID]?.toString()?.let { JsonSchemaDocumentId.existingId(it) } ?: return null
        val tabKey = properties[TAB_KEY]?.toString() ?: return null
        val widgetKey = properties[WIDGET_KEY]?.toString() ?: return null
        val pageable = properties[PAGEABLE] as Pageable?
        return when (val widget = caseWidgetService.getCaseWidget(documentId, tabKey, widgetKey)) {
            is TableCaseWidgetDto -> ContainerParam(
                containerId = widget.key,
                pageable = pageable ?: PageRequest.of(0, widget.properties.defaultPageSize),
                filters = emptyMap()
            )

            is InteractiveTableCaseWidgetDto -> ContainerParam(
                containerId = widget.key,
                pageable = pageable ?: PageRequest.of(0, widget.properties.defaultPageSize),
                filters = widget.properties.filters
                    .flatMap { ContainerParam.fromFilter(it, properties[it.key]) }
                    .toMap()
            )

            is CollectionCaseWidgetDto -> ContainerParam(
                containerId = widget.key,
                pageable = pageable ?: PageRequest.of(0, widget.properties.defaultPageSize),
                filters = emptyMap()
            )

            else -> null
        }
    }

    private fun toValueFunction(data: JsonNode): Function<String, Any?> {
        return Function { jsonPointer ->
            objectMapper.treeToValue<Any?>(data.at(jsonPointer))
        }
    }
}
