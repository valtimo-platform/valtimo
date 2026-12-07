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

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.bind.Bindable
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.context.properties.source.ConfigurationPropertySources
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.env.SystemEnvironmentPropertySource

class ExternalPluginHostSecurityPropertiesTest {

    @Test
    fun `defaults to the legacy behaviour - nothing configured accepts any origin`() {
        val properties = bind(emptyMap())

        assertThat(properties.effectiveAllowedHostOrigins).isEmpty()
        assertThat(properties.allowAnyHostOrigin).isNull()
        assertThat(properties.effectiveAllowAnyHostOrigin).isTrue()
        assertThat(properties.allowPlaintextHostTransport).isFalse()
    }

    @Test
    fun `enforces a configured allowlist when the opt-out is unset`() {
        val properties = bind(mapOf("valtimo.external-plugin.allowed-host-origins" to "https://a.example.com"))

        assertThat(properties.effectiveAllowAnyHostOrigin).isFalse()
    }

    @Test
    fun `explicit false denies all when the allowlist is empty`() {
        val properties = bind(mapOf("valtimo.external-plugin.allow-any-host-origin" to "false"))

        assertThat(properties.effectiveAllowAnyHostOrigin).isFalse()
    }

    @Test
    fun `explicit true accepts any origin even with an allowlist`() {
        val properties = bind(
            mapOf(
                "valtimo.external-plugin.allowed-host-origins" to "https://a.example.com",
                "valtimo.external-plugin.allow-any-host-origin" to "true",
            )
        )

        assertThat(properties.effectiveAllowAnyHostOrigin).isTrue()
    }

    @Test
    fun `combines indexed environment variables set in two places of one container`() {
        // Platform sets _0, customer adds _1: one env, one property source, so Spring merges them.
        val properties = bindEnvironment(
            mapOf(
                "VALTIMO_EXTERNALPLUGIN_ALLOWEDHOSTORIGINS_0" to "https://platform.example.com",
                "VALTIMO_EXTERNALPLUGIN_ALLOWEDHOSTORIGINS_1" to "https://customer.example.org",
            )
        )

        assertThat(properties.effectiveAllowedHostOrigins)
            .containsExactly("https://platform.example.com", "https://customer.example.org")
        assertThat(properties.effectiveAllowAnyHostOrigin).isFalse()
    }

    @Test
    fun `binds a comma-separated value`() {
        val properties = bind(
            mapOf("valtimo.external-plugin.allowed-host-origins" to "https://a.example.com, https://b.example.com")
        )

        assertThat(properties.effectiveAllowedHostOrigins)
            .containsExactly("https://a.example.com", "https://b.example.com")
    }

    @Test
    fun `binds a YAML list`() {
        val properties = bind(
            mapOf(
                "valtimo.external-plugin.allowed-host-origins[0]" to "https://a.example.com",
                "valtimo.external-plugin.allowed-host-origins[1]" to "https://b.example.com",
            )
        )

        assertThat(properties.effectiveAllowedHostOrigins)
            .containsExactly("https://a.example.com", "https://b.example.com")
    }

    @Test
    fun `binds indexed environment variables in the canonical form`() {
        val properties = bindEnvironment(
            mapOf(
                "VALTIMO_EXTERNALPLUGIN_ALLOWEDHOSTORIGINS_0" to "https://a.example.com",
                "VALTIMO_EXTERNALPLUGIN_ALLOWEDHOSTORIGINS_1" to "https://b.example.com",
                "VALTIMO_EXTERNALPLUGIN_ADDITIONALALLOWEDHOSTORIGINS_0" to "https://c.example.org",
                "VALTIMO_EXTERNALPLUGIN_ALLOWANYHOSTORIGIN" to "false",
            )
        )

        assertThat(properties.effectiveAllowedHostOrigins)
            .containsExactly("https://a.example.com", "https://b.example.com", "https://c.example.org")
    }

    @Test
    fun `binds indexed environment variables with underscores for dashes`() {
        val properties = bindEnvironment(
            mapOf(
                "VALTIMO_EXTERNAL_PLUGIN_ALLOWED_HOST_ORIGINS_0" to "https://a.example.com",
                "VALTIMO_EXTERNAL_PLUGIN_ALLOWED_HOST_ORIGINS_1" to "https://b.example.com",
            )
        )

        assertThat(properties.effectiveAllowedHostOrigins)
            .containsExactly("https://a.example.com", "https://b.example.com")
    }

    @Test
    fun `binds a comma-separated environment variable`() {
        val properties = bindEnvironment(
            mapOf("VALTIMO_EXTERNALPLUGIN_ALLOWEDHOSTORIGINS" to "https://a.example.com,https://b.example.com")
        )

        assertThat(properties.effectiveAllowedHostOrigins)
            .containsExactly("https://a.example.com", "https://b.example.com")
    }

    @Test
    fun `merges the platform and the additional allowlist without duplicates or blanks`() {
        val properties = bind(
            mapOf(
                "valtimo.external-plugin.allowed-host-origins" to "https://platform.example.com",
                "valtimo.external-plugin.additional-allowed-host-origins[0]" to "https://customer.example.org",
                "valtimo.external-plugin.additional-allowed-host-origins[1]" to " ",
                "valtimo.external-plugin.additional-allowed-host-origins[2]" to "https://platform.example.com",
            )
        )

        assertThat(properties.effectiveAllowedHostOrigins)
            .containsExactly("https://platform.example.com", "https://customer.example.org")
    }


    private fun bind(values: Map<String, String>): ExternalPluginHostSecurityProperties =
        Binder(MapConfigurationPropertySource(values)).bindOrCreate(PREFIX, TARGET)

    private fun bindEnvironment(variables: Map<String, Any>): ExternalPluginHostSecurityProperties {
        val environment = StandardEnvironment()
        environment.propertySources.addFirst(
            // Spring maps env-var names only for a source named `systemEnvironment` or `*-systemEnvironment`.
            SystemEnvironmentPropertySource(
                "test-" + StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                variables,
            )
        )
        return Binder(ConfigurationPropertySources.get(environment)).bindOrCreate(PREFIX, TARGET)
    }

    private companion object {
        const val PREFIX = "valtimo.external-plugin"
        val TARGET: Bindable<ExternalPluginHostSecurityProperties> =
            Bindable.of(ExternalPluginHostSecurityProperties::class.java)
    }
}
