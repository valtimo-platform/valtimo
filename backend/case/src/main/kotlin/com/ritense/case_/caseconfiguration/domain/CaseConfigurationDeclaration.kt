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

package com.ritense.case_.caseconfiguration.domain

import jakarta.persistence.Column
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table

@Entity
@Table(name = "case_configuration_declaration")
data class CaseConfigurationDeclaration(
    @EmbeddedId
    val id: CaseConfigurationDeclarationId,
    @Column(name = "default_value")
    val defaultValue: String?,
    @Enumerated(EnumType.STRING)
    @Column(name = "value_type", nullable = false)
    val type: CaseConfigurationValueType = CaseConfigurationValueType.TEXT,
) {
    init {
        CaseConfigurationKey.validateValue(defaultValue)
        type.validate(defaultValue)
    }
}
