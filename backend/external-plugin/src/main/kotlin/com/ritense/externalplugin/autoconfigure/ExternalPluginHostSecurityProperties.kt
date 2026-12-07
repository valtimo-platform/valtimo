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

package com.ritense.externalplugin.autoconfigure

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Which plugin host addresses GZAC may register or repoint to. Bound via the Binder, not `@Value`:
 * `@Value` reads only a comma-separated string and silently drops YAML lists and indexed env vars.
 */
@ConfigurationProperties(prefix = "valtimo.external-plugin")
data class ExternalPluginHostSecurityProperties(
    /** Platform default. `scheme://host[:port]`, optional leading `*.`. */
    val allowedHostOrigins: List<String> = emptyList(),
    /** Customer additions, merged with [allowedHostOrigins] — never replaces it. */
    val additionalAllowedHostOrigins: List<String> = emptyList(),
    /**
     * `true` accepts any origin, `false` enforces the allowlist even when empty (deny all). Unset =
     * legacy: an empty allowlist accepts any origin. Next major: unset = `false`.
     */
    val allowAnyHostOrigin: Boolean? = null,
    /** Opt-in: plain HTTP to a non-loopback host. Off by default — pushes carry secrets. */
    val allowPlaintextHostTransport: Boolean = false,
) {
    val effectiveAllowedHostOrigins: List<String>
        get() = (allowedHostOrigins + additionalAllowedHostOrigins)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    val effectiveAllowAnyHostOrigin: Boolean
        get() = allowAnyHostOrigin ?: effectiveAllowedHostOrigins.isEmpty()
}
