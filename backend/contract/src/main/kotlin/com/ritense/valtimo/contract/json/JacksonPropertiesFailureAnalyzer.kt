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
package com.ritense.valtimo.contract.json

import org.springframework.boot.context.properties.bind.BindException
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer
import org.springframework.boot.diagnostics.FailureAnalysis
import org.springframework.core.Ordered
import org.springframework.core.convert.ConversionFailedException

/**
 * Spring Boot 4 binds `spring.jackson.*` to Jackson 3, which moved the date, time and enum features out of
 * `serialization` and `deserialization`, and dropped some Jackson 2 features. A Boot 3 key that names such a feature
 * stops startup.
 */
class JacksonPropertiesFailureAnalyzer : AbstractFailureAnalyzer<BindException>(), Ordered {

    override fun analyze(rootFailure: Throwable, cause: BindException): FailureAnalysis? {
        val group = cause.name.toString()
        if (!JACKSON_FEATURE_GROUP.matches(group)) {
            return null
        }
        val feature = generateSequence(cause.cause) { it.cause }
            .filterIsInstance<ConversionFailedException>()
            .firstOrNull()
            ?.value
            ?.toString()
        val name = "$group.${feature ?: "*"}"
        val jackson3Key = feature?.let {
            JacksonDefaultsEnvironmentPostProcessor.jackson3Key(name.replaceFirst("spring.jackson.", "spring.jackson2."))
        }
        val action = if (jackson3Key != null && jackson3Key != name) {
            "Jackson 3 moved this feature. Use '$jackson3Key' instead."
        } else {
            "Jackson 3 doesn't have this feature. Remove the property, or find its replacement in the Jackson 3 " +
                "feature enums."
        }
        return FailureAnalysis(
            "Property '$name' names a Jackson 2 feature that Spring Boot 4's Jackson 3 configuration doesn't support.",
            action,
            cause
        )
    }

    override fun getOrder() = Ordered.HIGHEST_PRECEDENCE

    companion object {
        private val JACKSON_FEATURE_GROUP =
            Regex("""spring\.jackson\.(serialization|deserialization|mapper|parser|generator)""")
    }
}
