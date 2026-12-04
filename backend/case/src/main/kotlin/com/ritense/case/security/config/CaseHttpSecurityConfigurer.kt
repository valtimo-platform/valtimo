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

package com.ritense.case.security.config

import com.ritense.valtimo.contract.authentication.AuthoritiesConstants.ADMIN
import com.ritense.valtimo.contract.authentication.AuthoritiesConstants.USER
import com.ritense.valtimo.contract.security.config.HttpConfigurerConfigurationException
import com.ritense.valtimo.contract.security.config.HttpSecurityConfigurer
import org.springframework.http.HttpMethod.DELETE
import org.springframework.http.HttpMethod.GET
import org.springframework.http.HttpMethod.PATCH
import org.springframework.http.HttpMethod.POST
import org.springframework.http.HttpMethod.PUT
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.util.matcher.AntPathRequestMatcher.antMatcher

class CaseHttpSecurityConfigurer : HttpSecurityConfigurer {

    override fun configure(http: HttpSecurity) {
        try {
            http.authorizeHttpRequests { requests ->
                requests.requestMatchers(antMatcher(GET, LIST_COLUMN_URL)).authenticated()
                    .requestMatchers(antMatcher(POST, LIST_COLUMN_URL)).hasAuthority(ADMIN) // Deprecated
                    .requestMatchers(antMatcher(PUT, LIST_COLUMN_URL)).hasAuthority(ADMIN) // Deprecated
                    .requestMatchers(antMatcher(DELETE, "$LIST_COLUMN_URL/{columnKey}"))
                    .hasAuthority(ADMIN) // Deprecated
                    .requestMatchers(antMatcher(GET, "/api/v1/case-definition")).authenticated()
                    .requestMatchers(antMatcher(GET, "/api/management/v1/case-definition")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "/api/management/v1/case-definition/{caseDefinitionName}/version"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "/api/v1/case-definition/{caseDefinitionKey}/settings"))
                    .authenticated()
                    .requestMatchers(
                        antMatcher(
                            GET,
                            "/api/v1/case-definition/{caseDefinitionkey}/version/{caseDefinitionVersionTag}/tab"
                        )
                    ).authenticated() // Deprecated
                    .requestMatchers(antMatcher(GET, "/api/v1/document/{documentId}/tab")).authenticated()
                    .requestMatchers(antMatcher(POST, "/api/v1/case/{caseDefinitionName}/search")).authenticated()
                    .requestMatchers(antMatcher(POST, "/api/v1/case/{caseDefinitionKey}/stored-quick-search")).authenticated()
                    .requestMatchers(antMatcher(DELETE, "/api/v1/case/{caseDefinitionKey}/stored-quick-search/{title}")).authenticated()
                    .requestMatchers(antMatcher(GET, "/api/v1/case/{caseDefinitionKey}/stored-quick-search")).authenticated()
                    .requestMatchers(antMatcher(POST, "/api/v1/case/{caseDefinitionName}/export")).authenticated()
                    .requestMatchers(antMatcher(GET, "/api/v1/case/{caseDefinitionKey}/hidden-list-column")).authenticated()
                    .requestMatchers(antMatcher(POST, "/api/v1/case/{caseDefinitionKey}/hidden-list-column")).authenticated()
                    .requestMatchers(antMatcher(GET, "/api/v1/case/{caseDefinitionName}/hidden-task-list-column")).authenticated()
                    .requestMatchers(antMatcher(POST, "/api/v1/case/{caseDefinitionName}/hidden-task-list-column")).authenticated()
                    .requestMatchers(antMatcher(GET, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/configuration-issues")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/dangling-plugin-configurations")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/plugin-configuration-mappings")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/settings")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PATCH, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/settings")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "/api/management/v1/case-definition/{caseDefinitionKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/active")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "/api/management/v1/case-definition/{key}/version/{version}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, "/api/management/v1/case-definition/{key}/version/{version}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PATCH, "/api/management/v1/case-definition/{key}/version/{version}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "/api/management/v1/case-definition/draft")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "/api/management/v1/case-definition/{key}/version/{version}/finalize")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, MANAGEMENT_CASE_LIST_COLUMN_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, MANAGEMENT_CASE_LIST_COLUMN_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, MANAGEMENT_CASE_LIST_COLUMN_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, MANAGEMENT_CASE_LIST_COLUMN_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, "$MANAGEMENT_CASE_LIST_COLUMN_URL/{columnKey}"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, CASE_COLUMN_URL)).authenticated()
                    .requestMatchers(antMatcher(GET, MANAGEMENT_TASK_LIST_COLUMN_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, MANAGEMENT_TASK_LIST_COLUMN_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, MANAGEMENT_TASK_LIST_COLUMN_V2_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$MANAGEMENT_TASK_LIST_COLUMN_URL/{columnKey}"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, "$MANAGEMENT_TASK_LIST_COLUMN_URL/{columnKey}"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, MANAGEMENT_TAB_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, MANAGEMENT_TAB_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$MANAGEMENT_TAB_URL/{tabKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, "$MANAGEMENT_TAB_URL/{tabKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_TAB_URL/{tabKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, MANAGEMENT_TAB_URL)).hasAuthority(ADMIN)
                    .requestMatchers(
                        antMatcher(
                            GET,
                            "/api/management/v1/case/{caseDefinitionName}/version/{caseDefinitionVersion}/export"
                        )
                    ).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "/api/management/v1/case/import")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "/api/management/v1/case/import/preview")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "/api/management/v1/case-definition/check")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_WIDGET_TAB_URL/{tabKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "$MANAGEMENT_WIDGET_TAB_URL/{tabKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, METROLINE_AVAILABLE_MODES_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$DOCUMENT_WIDGET_TAB_URL/{tabKey}/widget/{widgetKey}"))
                    .hasAuthority(USER)
                    .requestMatchers(antMatcher(GET, "$DOCUMENT_WIDGET_TAB_URL/{tabKey}/data"))
                    .hasAuthority(USER)
                    .requestMatchers(antMatcher(GET, "$DOCUMENT_WIDGET_TAB_URL/{tabKey}")).hasAuthority(USER)
                    .requestMatchers(antMatcher(GET, "$DOCUMENT_EXTERNAL_PLUGIN_TAB_URL/{tabKey}")).hasAuthority(USER)
                    .requestMatchers(antMatcher(POST, MANAGEMENT_HEADER_WIDGET_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, MANAGEMENT_HEADER_WIDGET_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, MANAGEMENT_HEADER_WIDGET_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, MANAGEMENT_HEADER_WIDGET_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$DOCUMENT_WIDGET_TAB_URL/{tabKey}/widget/{widgetKey}"))
                    .hasAuthority(USER)
                    .requestMatchers(antMatcher(GET, HEADER_WIDGET_URL))
                    .hasAuthority(USER)
                    .requestMatchers(antMatcher(GET, "$HEADER_WIDGET_URL/data")).hasAuthority(USER)
                    .requestMatchers(antMatcher(GET, "/api/management/v1/case-definition/{key}/version/{version}/finalizable")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, STARTABLE_ITEMS_PATH)).authenticated()
                    .requestMatchers(antMatcher(GET, MANAGEMENT_STARTABLE_ITEMS_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, MANAGEMENT_STARTABLE_ITEMS_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, "$MANAGEMENT_STARTABLE_ITEMS_URL/{itemKey}/version/{versionTag}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, "$MANAGEMENT_STARTABLE_ITEMS_URL/{itemKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$MANAGEMENT_STARTABLE_ITEMS_URL/order")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_STARTABLE_ITEMS_URL/{itemKey}/version/{versionTag}/properties")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_STARTABLE_ITEMS_URL/{itemKey}/properties")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$MANAGEMENT_STARTABLE_ITEMS_URL/{itemKey}/version/{versionTag}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$MANAGEMENT_STARTABLE_ITEMS_URL/{itemKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, CASE_DEFINITION_GROUP_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$CASE_DEFINITION_GROUP_URL/{groupKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, CASE_DEFINITION_GROUP_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$CASE_DEFINITION_GROUP_URL/{groupKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, "$CASE_DEFINITION_GROUP_URL/{groupKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$CASE_DEFINITION_GROUP_URL/{groupKey}/member")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "$CASE_DEFINITION_GROUP_URL/{groupKey}/member")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, "$CASE_DEFINITION_GROUP_URL/{groupKey}/member/{caseDefinitionKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$CASE_DEFINITION_GROUP_URL/{groupKey}/member/order")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$CASE_DEFINITION_GROUP_URL/{groupKey}/list-column")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$CASE_DEFINITION_GROUP_URL/{groupKey}/list-column")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$CASE_DEFINITION_GROUP_URL/{groupKey}/list-column/{columnKey}/path-mapping")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$CASE_DEFINITION_GROUP_URL/{groupKey}/list-column/{columnKey}/path-mapping")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$CASE_DEFINITION_GROUP_URL/{groupKey}/search-field")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$CASE_DEFINITION_GROUP_URL/{groupKey}/search-field")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$CASE_DEFINITION_GROUP_URL/{groupKey}/search-field/{fieldKey}/path-mapping")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(PUT, "$CASE_DEFINITION_GROUP_URL/{groupKey}/search-field/{fieldKey}/path-mapping")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$CASE_DEFINITION_GROUP_URL/{groupKey}/export")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "$CASE_DEFINITION_GROUP_URL/import")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, USER_CASE_DEFINITION_GROUP_URL)).authenticated()
                    .requestMatchers(antMatcher(GET, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}")).authenticated()
                    .requestMatchers(antMatcher(GET, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/member")).authenticated()
                    .requestMatchers(antMatcher(GET, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/list-column")).authenticated()
                    .requestMatchers(antMatcher(GET, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/search-field")).authenticated()
                    .requestMatchers(antMatcher(GET, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/hidden-list-column")).authenticated()
                    .requestMatchers(antMatcher(POST, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/hidden-list-column")).authenticated()
                    .requestMatchers(antMatcher(GET, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/internal-status")).authenticated()
                    .requestMatchers(antMatcher(POST, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/search")).authenticated()
                    .requestMatchers(antMatcher(GET, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/stored-quick-search")).authenticated()
                    .requestMatchers(antMatcher(POST, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/stored-quick-search")).authenticated()
                    .requestMatchers(antMatcher(DELETE, "$USER_CASE_DEFINITION_GROUP_URL/{groupKey}/stored-quick-search/{title}")).authenticated()
                    .requestMatchers(antMatcher(GET, "/api/v1/pinned-item")).authenticated()
                    .requestMatchers(antMatcher(POST, "/api/v1/pinned-item")).authenticated()
                    .requestMatchers(antMatcher(DELETE, "/api/v1/pinned-item/{itemType}/{itemKey}")).authenticated()
                    .requestMatchers(antMatcher(GET, MANAGEMENT_MIGRATION_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, MANAGEMENT_MIGRATION_URL)).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_MIGRATION_URL/suggestion/activity-mapping")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "$MANAGEMENT_MIGRATION_URL/suggestion/activity-mapping/validate")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_MIGRATION_URL/suggestion/building-block")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_MIGRATION_URL/suggestion/building-block/linked")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_MIGRATION_URL/suggestion/running-process")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_MIGRATION_URL/{migrationKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(DELETE, "$MANAGEMENT_MIGRATION_URL/{migrationKey}")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_MIGRATION_URL/{migrationKey}/status")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "$MANAGEMENT_MIGRATION_URL/{migrationKey}/start")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(POST, "$MANAGEMENT_MIGRATION_URL/{migrationKey}/dry-run")).hasAuthority(ADMIN)
                    .requestMatchers(antMatcher(GET, "$MANAGEMENT_MIGRATION_URL/{migrationKey}/dry-run/status")).hasAuthority(ADMIN)
            }
        } catch (e: Exception) {
            throw HttpConfigurerConfigurationException(e)
        }
    }

    companion object {

        private const val LIST_COLUMN_URL = "/api/v1/case/{caseDefinitionName}/list-column"
        private const val CASE_COLUMN_URL = "/api/v1/case/{caseDefinitionName}/task-list-column"
        private const val MANAGEMENT_CASE_LIST_COLUMN_URL = "/api/management/v1/case/{caseDefinitionName}/list-column"
        private const val MANAGEMENT_TASK_LIST_COLUMN_URL =
            "/api/management/v1/case/{caseDefinitionName}/task-list-column"
        private const val MANAGEMENT_TASK_LIST_COLUMN_V2_URL =
            "/api/management/v2/case/{caseDefinitionName}/task-list-column"
        private const val MANAGEMENT_TAB_URL =
            "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/tab"
        private const val MANAGEMENT_WIDGET_TAB_URL =
            "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/widget-tab"
        private const val DOCUMENT_WIDGET_TAB_URL = "/api/v1/document/{documentId}/widget-tab"
        private const val DOCUMENT_EXTERNAL_PLUGIN_TAB_URL =
            "/api/v1/document/{documentId}/external-plugin-tab"
        private const val MANAGEMENT_HEADER_WIDGET_URL =
            "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/header-widget"
        private const val HEADER_WIDGET_URL =
            "/api/v1/case/{documentId}/header-widget"
        private const val STARTABLE_ITEMS_PATH = "/api/v1/case/startable-item"
        private const val MANAGEMENT_STARTABLE_ITEMS_URL =
            "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/startable-item"
        private const val MANAGEMENT_MIGRATION_URL =
            "/api/management/v1/case-definition/{caseDefinitionKey}/version/{caseDefinitionVersionTag}/migration"
        private const val METROLINE_AVAILABLE_MODES_URL = "/api/management/v1/metroline/available-modes"
        private const val CASE_DEFINITION_GROUP_URL = "/api/management/v1/case-definition-group"
        private const val USER_CASE_DEFINITION_GROUP_URL = "/api/v1/case-definition-group"
    }
}