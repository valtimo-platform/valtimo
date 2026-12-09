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

package com.ritense.buildingblock.web.rest

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.buildingblock.BaseIntegrationTest
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.buildingblock.service.BuildingBlockDecisionService
import com.ritense.buildingblock.service.BuildingBlockFormDefinitionService
import com.ritense.buildingblock.web.rest.dto.CreateBuildingBlockDefinitionDto
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinitionId
import com.ritense.document.repository.impl.JsonSchemaDocumentDefinitionRepository
import com.ritense.form.repository.FormDefinitionRepository
import com.ritense.formflow.domain.definition.FormFlowDefinition
import com.ritense.formflow.domain.definition.FormFlowDefinitionId
import com.ritense.formflow.repository.FormFlowDefinitionRepository
import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.process.ProcessConstants.OPERATON_BUILDING_BLOCK_DEFINITION_VERSION_TAG_PREFIX
import jakarta.persistence.EntityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Transactional
class BuildingBlockDefinitionDeletionIT @Autowired constructor(
    private val mockMvc: MockMvc,
    private val entityManager: EntityManager,
    private val repositoryService: RepositoryService,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val buildingBlockDecisionService: BuildingBlockDecisionService,
    private val buildingBlockFormDefinitionService: BuildingBlockFormDefinitionService,
    private val formDefinitionRepository: FormDefinitionRepository,
    private val formFlowDefinitionRepository: FormFlowDefinitionRepository,
    private val jsonSchemaDocumentDefinitionRepository: JsonSchemaDocumentDefinitionRepository,
) : BaseIntegrationTest() {

    @Test
    @WithMockUser
    fun `should delete a draft version together with its content`() {
        val id = createDefinitionWithContent()

        deleteAndAssertContentGone(id)
    }

    @Test
    @WithMockUser
    fun `should delete a final version together with its content`() {
        val id = createDefinitionWithContent()
        runWithoutAuthorization { buildingBlockManagementService.finalize(id.key, id.versionTag.toString()) }

        deleteAndAssertContentGone(id)
    }

    @Test
    @WithMockUser
    fun `should leave the content of other versions alone`() {
        val deleted = createDefinitionWithContent()
        val kept = createDefinitionWithContent()

        deleteAndAssertContentGone(deleted)

        assertContent(kept, present = true)
    }

    private fun deleteAndAssertContentGone(id: BuildingBlockDefinitionId) {
        assertContent(id, present = true)

        mockMvc.delete("/api/management/v1/building-block/{key}/version/{versionTag}", id.key, id.versionTag.toString())
            .andExpect { status { isOk() } }
        entityManager.flush()
        entityManager.clear()

        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
        assertContent(id, present = false)
    }

    private fun assertContent(id: BuildingBlockDefinitionId, present: Boolean) {
        val versionTag = OPERATON_BUILDING_BLOCK_DEFINITION_VERSION_TAG_PREFIX + id
        val expectedCount = if (present) 1L else 0L

        assertThat(repositoryService.createProcessDefinitionQuery().versionTag(versionTag).count())
            .isEqualTo(expectedCount)
        assertThat(processDefinitionBuildingBlockDefinitionRepository.findAllByIdBuildingBlockDefinitionId(id))
            .hasSize(expectedCount.toInt())
        assertThat(repositoryService.createDecisionDefinitionQuery().versionTag(versionTag).count())
            .isEqualTo(expectedCount)
        assertThat(formDefinitionRepository.findAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag))
            .hasSize(expectedCount.toInt())
        assertThat(formFlowDefinitionRepository.findAllByBlueprintId(BlueprintType.BUILDING_BLOCK, id.key, id.versionTag))
            .hasSize(expectedCount.toInt())
        assertThat(jsonSchemaDocumentDefinitionRepository.existsById(JsonSchemaDocumentDefinitionId.forBuildingBlock(id.key, id)))
            .isEqualTo(present)
    }

    private fun createDefinitionWithContent(): BuildingBlockDefinitionId {
        val key = "deletion-${UUID.randomUUID().toString().take(8)}"
        val id = BuildingBlockDefinitionId.of(key, "1.0.0")

        runWithoutAuthorization {
            buildingBlockManagementService.create(
                CreateBuildingBlockDefinitionDto(key, id.versionTag.toString(), "Deletion block", null)
            )
            buildingBlockDecisionService.deployDecisionDefinition(id, "$key.dmn", dmn("$key-decision").byteInputStream())
            buildingBlockFormDefinitionService.createFormDefinition(id, "$key-form", "{}")
        }
        formFlowDefinitionRepository.save(FormFlowDefinition(FormFlowDefinitionId.existingId("$key-flow", id), "start", emptySet()))

        entityManager.flush()
        entityManager.clear()
        return id
    }

    private fun dmn(decisionKey: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <definitions xmlns="https://www.omg.org/spec/DMN/20191111/MODEL/" id="definitions_$decisionKey" name="DRD" namespace="http://camunda.org/schema/1.0/dmn">
          <decision id="$decisionKey" name="Decision">
            <decisionTable id="decisionTable_1">
              <input id="input_1">
                <inputExpression id="inputExpression_1" typeRef="string"><text>input</text></inputExpression>
              </input>
              <output id="output_1" name="result" typeRef="string" />
            </decisionTable>
          </decision>
        </definitions>
    """.trimIndent()
}
