/*
 * Copyright 2015-2025 Ritense BV, the Netherlands.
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

package com.ritense.buildingblock.repository

import com.ritense.buildingblock.domain.definition.BuildingBlockDefinition
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import com.ritense.buildingblock.exception.UnknownBuildingBlockDefinitionException
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface BuildingBlockDefinitionRepository :
    JpaRepository<BuildingBlockDefinition, BuildingBlockDefinitionId>,
    JpaSpecificationExecutor<BuildingBlockDefinition> {

    fun findAllByIdKeyOrderByIdVersionTag(key: String): List<BuildingBlockDefinition>
    fun findAllByIdKey(key: String, pageable: Pageable): Page<BuildingBlockDefinition>

    /**
     * Identifiers only: SemVer ranking happens in Kotlin, so this reads just two varchar columns.
     */
    @Query("select definition.id from BuildingBlockDefinition definition")
    fun findAllIds(): List<BuildingBlockDefinitionId>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select definition from BuildingBlockDefinition definition where definition.id = :id")
    fun findByIdForUpdate(@Param("id") id: BuildingBlockDefinitionId): BuildingBlockDefinition?

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select definition from BuildingBlockDefinition definition where definition.id = :id")
    fun findByIdForShare(@Param("id") id: BuildingBlockDefinitionId): BuildingBlockDefinition?
}

fun BuildingBlockDefinitionRepository.lockForNewReference(id: BuildingBlockDefinitionId): BuildingBlockDefinition =
    findByIdForShare(id) ?: throw UnknownBuildingBlockDefinitionException(id)
