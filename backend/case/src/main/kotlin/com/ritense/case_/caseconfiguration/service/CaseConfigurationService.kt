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

package com.ritense.case_.caseconfiguration.service

import com.ritense.authorization.Action
import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.request.EntityAuthorizationRequest
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationDeclaration
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationDeclarationId
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationEnvironmentValue
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationEnvironmentValueId
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationValueType
import com.ritense.case_.caseconfiguration.exception.CaseConfigurationAlreadyExistsException
import com.ritense.case_.caseconfiguration.exception.CaseConfigurationNotFoundException
import com.ritense.case_.caseconfiguration.repository.CaseConfigurationDeclarationRepository
import com.ritense.case_.caseconfiguration.repository.CaseConfigurationEnvironmentValueRepository
import com.ritense.case_.repository.CaseDefinitionRepository
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.case_.CaseDefinitionChecker
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Transactional
@Service
@SkipComponentScan
class CaseConfigurationService(
    private val declarationRepository: CaseConfigurationDeclarationRepository,
    private val environmentValueRepository: CaseConfigurationEnvironmentValueRepository,
    private val caseDefinitionRepository: CaseDefinitionRepository,
    private val caseDefinitionChecker: CaseDefinitionChecker,
    private val authorizationService: AuthorizationService,
) {

    @Transactional(readOnly = true)
    fun getDeclarations(caseDefinitionId: CaseDefinitionId): List<CaseConfigurationDeclaration> {
        return declarationRepository.findAllByIdCaseDefinitionIdOrderByIdKey(caseDefinitionId)
    }

    @Transactional(readOnly = true)
    fun getDeclaredKeys(caseDefinitionKey: String): List<String> {
        return declarationRepository.findAllByIdCaseDefinitionIdKey(caseDefinitionKey)
            .map { it.id.key }
            .distinct()
            .sorted()
    }

    @Transactional(readOnly = true)
    fun getConfiguration(caseDefinitionId: CaseDefinitionId): List<CaseConfigurationItem> {
        val environmentValues = environmentValueRepository.findAllByIdCaseDefinitionKey(caseDefinitionId.key)
            .associate { it.id.key to it.value }
        return getDeclarations(caseDefinitionId).map {
            CaseConfigurationItem(it.id.key, it.type, it.defaultValue, environmentValues[it.id.key])
        }
    }

    @Transactional(readOnly = true)
    fun getConfiguration(caseDefinitionId: CaseDefinitionId, key: String): CaseConfigurationItem {
        val declaration = getDeclaration(caseDefinitionId, key)
        return CaseConfigurationItem(key, declaration.type, declaration.defaultValue, findEnvironmentValue(caseDefinitionId.key, key))
    }

    @Transactional(readOnly = true)
    fun resolveValue(caseDefinitionId: CaseDefinitionId, key: String): Any? {
        val declaration = getDeclaration(caseDefinitionId, key)
        val environmentValue = findEnvironmentValue(caseDefinitionId.key, key)
            ?: return declaration.defaultValue?.let(declaration.type::parse)
        // Environment value is shared across versions, so another version may have declared another type
        return try {
            declaration.type.parse(environmentValue)
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException(
                "Environment value of configuration key '$key' does not match type '${declaration.type.value}' " +
                    "declared on case definition '$caseDefinitionId'", e
            )
        }
    }

    fun exists(caseDefinitionId: CaseDefinitionId, key: String): Boolean {
        return declarationRepository.existsById(CaseConfigurationDeclarationId(caseDefinitionId, key))
    }

    fun createDeclaration(
        caseDefinitionId: CaseDefinitionId,
        key: String,
        defaultValue: String?,
        type: CaseConfigurationValueType = CaseConfigurationValueType.TEXT,
        checkEnvironmentValue: Boolean = true,
    ): CaseConfigurationDeclaration {
        denyManagementOperation()
        caseDefinitionChecker.assertCanUpdateCaseDefinition(caseDefinitionId)
        val id = CaseConfigurationDeclarationId(caseDefinitionId, key)
        if (declarationRepository.existsById(id)) {
            throw CaseConfigurationAlreadyExistsException(key, caseDefinitionId)
        }
        if (checkEnvironmentValue) {
            assertEnvironmentValueMatches(caseDefinitionId.key, key, type)
        }
        return declarationRepository.save(CaseConfigurationDeclaration(id, defaultValue?.let(type::normalize), type))
    }

    fun updateDeclaration(
        caseDefinitionId: CaseDefinitionId,
        key: String,
        defaultValue: String?,
        type: CaseConfigurationValueType? = null,
        checkEnvironmentValue: Boolean = true,
    ): CaseConfigurationDeclaration {
        denyManagementOperation()
        caseDefinitionChecker.assertCanUpdateCaseDefinition(caseDefinitionId)
        val declaration = getDeclaration(caseDefinitionId, key)
        val newType = type ?: declaration.type
        if (checkEnvironmentValue && newType != declaration.type) {
            assertEnvironmentValueMatches(caseDefinitionId.key, key, newType)
        }
        return declarationRepository.save(
            declaration.copy(defaultValue = defaultValue?.let(newType::normalize), type = newType)
        )
    }

    fun deleteDeclaration(caseDefinitionId: CaseDefinitionId, key: String) {
        denyManagementOperation()
        caseDefinitionChecker.assertCanUpdateCaseDefinition(caseDefinitionId)
        declarationRepository.delete(getDeclaration(caseDefinitionId, key))
        deleteUndeclaredEnvironmentValues(caseDefinitionId.key)
    }

    fun copyDeclarations(from: CaseDefinitionId, to: CaseDefinitionId) {
        getDeclarations(from).forEach {
            createDeclaration(to, it.id.key, it.defaultValue, it.type, checkEnvironmentValue = false)
        }
    }

    fun deleteAll(caseDefinitionId: CaseDefinitionId) {
        denyManagementOperation()
        declarationRepository.deleteAll(getDeclarations(caseDefinitionId))
        deleteUndeclaredEnvironmentValues(caseDefinitionId.key)
    }

    // Deliberately no draft check: environment values are environment state, not part of the definition
    fun setEnvironmentValue(caseDefinitionId: CaseDefinitionId, key: String, value: String): CaseConfigurationItem {
        denyManagementOperation()
        assertCaseDefinitionExists(caseDefinitionId)
        val declaration = getDeclaration(caseDefinitionId, key)
        if (value.isBlank()) {
            clearEnvironmentValue(caseDefinitionId, key)
            return CaseConfigurationItem(key, declaration.type, declaration.defaultValue, null)
        }
        // The value applies to every version, so it has to fit the type each version declares
        (listOf(declaration) + declarationRepository.findAllByIdCaseDefinitionIdKey(caseDefinitionId.key))
            .filter { it.id.key == key }
            .distinctBy { it.id }
            .forEach {
                try {
                    it.type.validate(value)
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException(
                        "${e.message}, as declared on case definition '${it.id.caseDefinitionId}'", e
                    )
                }
            }
        val normalized = declaration.type.normalize(value)
        environmentValueRepository.save(
            CaseConfigurationEnvironmentValue(CaseConfigurationEnvironmentValueId(caseDefinitionId.key, key), normalized)
        )
        return CaseConfigurationItem(key, declaration.type, declaration.defaultValue, normalized)
    }

    fun clearEnvironmentValue(caseDefinitionId: CaseDefinitionId, key: String) {
        denyManagementOperation()
        assertCaseDefinitionExists(caseDefinitionId)
        getDeclaration(caseDefinitionId, key)
        val id = CaseConfigurationEnvironmentValueId(caseDefinitionId.key, key)
        if (environmentValueRepository.existsById(id)) {
            environmentValueRepository.deleteById(id)
        }
    }

    // Environment values are shared across versions; keep them while any version still declares the key
    private fun deleteUndeclaredEnvironmentValues(caseDefinitionKey: String) {
        val declaredKeys = getDeclaredKeys(caseDefinitionKey).toSet()
        environmentValueRepository.deleteAll(
            environmentValueRepository.findAllByIdCaseDefinitionKey(caseDefinitionKey).filter { it.id.key !in declaredKeys }
        )
    }

    private fun assertEnvironmentValueMatches(caseDefinitionKey: String, key: String, type: CaseConfigurationValueType) {
        val environmentValue = findEnvironmentValue(caseDefinitionKey, key) ?: return
        try {
            type.validate(environmentValue)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException(
                "The environment value of configuration key '$key' is not a valid ${type.value}. " +
                    "Change the environment value or use the default value first.", e
            )
        }
    }

    private fun assertCaseDefinitionExists(caseDefinitionId: CaseDefinitionId) {
        require(caseDefinitionRepository.existsById(caseDefinitionId)) { "CaseDefinition $caseDefinitionId does not exist." }
    }

    private fun getDeclaration(caseDefinitionId: CaseDefinitionId, key: String): CaseConfigurationDeclaration {
        return declarationRepository.findByIdOrNull(CaseConfigurationDeclarationId(caseDefinitionId, key))
            ?: throw CaseConfigurationNotFoundException(key, caseDefinitionId)
    }

    private fun findEnvironmentValue(caseDefinitionKey: String, key: String): String? {
        return environmentValueRepository.findByIdOrNull(CaseConfigurationEnvironmentValueId(caseDefinitionKey, key))?.value
    }

    private fun denyManagementOperation() {
        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                Any::class.java,
                Action.deny()
            )
        )
    }
}
