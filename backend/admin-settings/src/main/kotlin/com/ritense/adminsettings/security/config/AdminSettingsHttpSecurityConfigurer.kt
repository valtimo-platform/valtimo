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

package com.ritense.adminsettings.security.config

import com.ritense.valtimo.contract.authentication.AuthoritiesConstants.ADMIN
import com.ritense.valtimo.contract.security.config.HttpConfigurerConfigurationException
import com.ritense.valtimo.contract.security.config.HttpSecurityConfigurer
import org.springframework.http.HttpMethod.DELETE
import org.springframework.http.HttpMethod.GET
import org.springframework.http.HttpMethod.POST
import org.springframework.http.HttpMethod.PUT
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern

class AdminSettingsHttpSecurityConfigurer : HttpSecurityConfigurer {

    override fun configure(http: HttpSecurity) {
        try {
            http.authorizeHttpRequests { requests ->
                requests
                    .requestMatchers(pathPattern(GET, "/api/v1/admin-settings/logos"))
                    .authenticated()
                    .requestMatchers(pathPattern(GET, "/api/management/v1/admin-settings/logo/{logoType}"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(POST, "/api/management/v1/admin-settings/logo/{logoType}"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(DELETE, "/api/management/v1/admin-settings/logo/{logoType}"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(GET, "/api/v1/admin-settings/feature-toggles"))
                    .authenticated()
                    .requestMatchers(pathPattern(PUT, "/api/management/v1/admin-settings/feature-toggles"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(DELETE, "/api/management/v1/admin-settings/feature-toggles/{key}"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(GET, "/api/v1/admin-settings/accent-colors"))
                    .authenticated()
                    .requestMatchers(pathPattern(PUT, "/api/management/v1/admin-settings/accent-colors"))
                    .hasAuthority(ADMIN)
                    .requestMatchers(pathPattern(GET, "/api/v1/admin-settings/menu-configuration"))
                    .authenticated()
                    .requestMatchers(pathPattern(PUT, "/api/management/v1/admin-settings/menu-configuration"))
                    .hasAuthority(ADMIN)
            }
        } catch (e: Exception) {
            throw HttpConfigurerConfigurationException(e)
        }
    }
}
