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

package com.ritense.formflow.security

import com.ritense.valtimo.contract.authentication.AuthoritiesConstants.ADMIN
import com.ritense.valtimo.contract.security.config.HttpConfigurerConfigurationException
import com.ritense.valtimo.contract.security.config.HttpSecurityConfigurer
import org.springframework.http.HttpMethod.DELETE
import org.springframework.http.HttpMethod.GET
import org.springframework.http.HttpMethod.POST
import org.springframework.http.HttpMethod.PUT
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern

class ValtimoFormFlowHttpSecurityConfigurer : HttpSecurityConfigurer {
    override fun configure(http: HttpSecurity) {
        try {
            http.authorizeHttpRequests { requests ->
                requests.requestMatchers(pathPattern(GET, "/api/v1/form-flow/{formFlowInstanceId}")).authenticated()
                    .requestMatchers(pathPattern(POST, "/api/v1/form-flow/{formFlowId}/step/{stepInstanceId}")).authenticated()
                    .requestMatchers(pathPattern(POST, "/api/v1/form-flow/{formFlowId}/back")).authenticated()
                    .requestMatchers(pathPattern(POST, "/api/v1/form-flow/{formFlowId}/save")).authenticated()
                    .requestMatchers(pathPattern(GET, "/api/v1/process-link/form-flow-definition")).hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(GET, "/api/v1/form-flow/instance/{formFlowInstanceId}")).authenticated()
                    .requestMatchers(pathPattern(POST, "/api/v1/form-flow/instance/{formFlowId}/step/instance/{stepInstanceId}")).authenticated()
                    .requestMatchers(pathPattern(POST, "/api/v1/form-flow/instance/{formFlowId}/back")).authenticated()
                    .requestMatchers(pathPattern(POST, "/api/v1/form-flow/instance/{formFlowId}/save")).authenticated()
                    .requestMatchers(pathPattern(POST, "/api/v1/form-flow/instance/{formFlowId}/step/instance/{stepInstanceId}/to/step/instance/{targetStepInstanceId}")).authenticated()
                    .requestMatchers(pathPattern(GET, "/api/v1/form-flow/instance/{formFlowId}/breadcrumbs")).authenticated()
                    .requestMatchers(pathPattern(GET, "/api/management/v1/form-flow-definition/schema")).hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(GET, "/api/management/v1/form-flow/registry")).hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(GET, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{versionTag}/form-flow-definition/process-link-option")).hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(GET, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{versionTag}/form-flow-definition")).hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(GET, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{versionTag}/form-flow-definition/{definitionKey}")).hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(DELETE, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{versionTag}/form-flow-definition/{definitionKey}")).hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(POST, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{versionTag}/form-flow-definition")).hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(PUT, "/api/management/v1/case-definition/{caseDefinitionKey}/version/{versionTag}/form-flow-definition/{definitionKey}")).hasAuthority(ADMIN)
            }
        } catch (e: Exception) {
            throw HttpConfigurerConfigurationException(e)
        }
    }
}
