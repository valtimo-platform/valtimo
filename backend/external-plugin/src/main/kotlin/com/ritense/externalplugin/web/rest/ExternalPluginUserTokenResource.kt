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

package com.ritense.externalplugin.web.rest

import com.ritense.authorization.annotation.RunWithoutAuthorization
import com.ritense.externalplugin.domain.ExternalPluginDefinitionStatus
import com.ritense.externalplugin.repository.ExternalPluginConfigurationRepository
import com.ritense.externalplugin.repository.ExternalPluginDefinitionRepository
import com.ritense.externalplugin.repository.ExternalPluginGrantedEndpointRepository
import com.ritense.externalplugin.service.ExternalPluginConfigurationService
import com.ritense.externalplugin.service.ExternalPluginUserTokenService
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.domain.ValtimoMediaType.APPLICATION_JSON_UTF8_VALUE
import com.ritense.valtimo.contract.endpoint.EndpointDescription
import com.ritense.valtimo.contract.utils.SecurityUtils
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.UUID

/**
 * Mints a short-lived, downscoped user token for an external plugin's iframe (via the Angular
 * parent-proxy). Deliberately a **non-management** `/api/v1/...` path so it is *not* ADMIN-gated:
 * any authenticated user may mint one, because the result is always bounded by PBAC ∩ the plugin
 * configuration's granted-endpoint allowlist. The minted token never grants
 * more than the requesting user already has.
 */
@Controller
@SkipComponentScan
@RequestMapping("/api/v1/external-plugin", produces = [APPLICATION_JSON_UTF8_VALUE])
class ExternalPluginUserTokenResource(
    private val configurationRepository: ExternalPluginConfigurationRepository,
    private val definitionRepository: ExternalPluginDefinitionRepository,
    private val grantedEndpointRepository: ExternalPluginGrantedEndpointRepository,
    private val userTokenService: ExternalPluginUserTokenService,
    private val configurationService: ExternalPluginConfigurationService,
) {

    /**
     * `@RunWithoutAuthorization` covers the plain configuration-existence read (no PBAC entity). It
     * does **not** affect the minted token: the user's login + roles are read from the still-intact
     * `SecurityContext`, so the result is always bounded by PBAC ∩ allowlist.
     */
    @RunWithoutAuthorization
    @EndpointDescription(
        en = "Mint a downscoped user token for an external plugin configuration",
        nl = "Versmald gebruikerstoken voor een externe-pluginconfiguratie aanmaken",
    )
    @PostMapping("/configuration/{configurationId}/user-token")
    fun mintUserToken(
        @PathVariable configurationId: UUID,
    ): ResponseEntity<UserTokenResponse> {
        val userLogin = SecurityUtils.getCurrentUserLogin()
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "No authenticated user")
        val roles = SecurityUtils.getCurrentUserRoles()

        val configuration = configurationRepository.findById(configurationId).orElseThrow {
            ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "External plugin configuration $configurationId not found",
            )
        }

        // A definition whose package content changed after acceptance no longer gets tokens of any
        // kind until an admin re-accepts it — the iframe surface goes dark alongside the host push.
        val definition = definitionRepository.findById(configuration.definitionId).orElse(null)
        if (definition?.requiresReacceptance == true) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "Plugin '${definition.pluginId}@${definition.version}' changed on its host and " +
                    "awaits re-acceptance by an administrator",
            )
        }
        if (definition?.status == ExternalPluginDefinitionStatus.UNAVAILABLE && !definition.isPlaceholder) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "Plugin '${definition.pluginId}@${definition.version}' is no longer served by its host " +
                    "(removed or replaced by another version)",
            )
        }

        val issued = userTokenService.issue(userLogin, roles, configurationId, configuration.tokenGeneration)
        // The configuration's granted endpoints ride along so the iframe host can precheck proxied
        // calls client-side (audit-C1). This leaks nothing: the caller just received a token scoped
        // to exactly these endpoints — the server-side allowlist remains authoritative.
        val grantedEndpoints = grantedEndpointRepository.findAllByConfigurationId(configurationId)
            .map { GrantedEndpointDto(it.httpMethod, it.endpointPattern) }
        // Same for the pages its screens may open in a new tab (`x-external-link`): the admin's own
        // configuration values, nothing a user of the surface could not see.
        val externalLinks = configurationService.getDerivedExternalLinks(configuration)
        return ResponseEntity.ok(UserTokenResponse(issued.token, issued.expiresAt, grantedEndpoints, externalLinks))
    }

    data class UserTokenResponse(
        val userToken: String,
        val expiresAt: Instant,
        val grantedEndpoints: List<GrantedEndpointDto>,
        /** Canonical links (`scheme://host[:port]/path`) the surface may open; empty allows no page. */
        val externalLinks: List<String>,
    )

    data class GrantedEndpointDto(
        val method: String,
        val pattern: String,
    )
}
