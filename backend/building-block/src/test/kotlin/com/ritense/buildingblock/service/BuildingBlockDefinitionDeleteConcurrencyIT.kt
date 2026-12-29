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

package com.ritense.buildingblock.service

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.buildingblock.BaseIntegrationTest
import com.ritense.buildingblock.domain.definition.BuildingBlockDefinition
import com.ritense.buildingblock.exception.BuildingBlockDefinitionInUseException
import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.repository.CaseDefinitionBuildingBlockLinkRepository
import com.ritense.buildingblock.web.rest.dto.CreateCaseDefinitionBuildingBlockLinkDto
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.repository.ProcessLinkRepository
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.service.OperatonProcessService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.operaton.bpm.engine.RepositoryService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.io.ByteArrayInputStream
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

class BuildingBlockDefinitionDeleteConcurrencyIT @Autowired constructor(
    private val transactionManager: PlatformTransactionManager,
    private val caseDefinitionBuildingBlockLinkService: CaseDefinitionBuildingBlockLinkService,
    private val caseDefinitionBuildingBlockLinkRepository: CaseDefinitionBuildingBlockLinkRepository,
    private val processLinkRepository: ProcessLinkRepository,
    private val repositoryService: RepositoryService,
    private val operatonProcessService: OperatonProcessService,
) : BaseIntegrationTest() {

    private val transactionTemplate by lazy { TransactionTemplate(transactionManager) }
    private val createdIds = mutableListOf<BuildingBlockDefinitionId>()
    private val deploymentIds = mutableListOf<String>()
    private val processLinkIds = mutableListOf<UUID>()

    @AfterEach
    fun cleanUp() {
        transactionTemplate.executeWithoutResult {
            processLinkIds.forEach { processLinkRepository.deleteById(it) }
            deploymentIds.forEach { repositoryService.deleteDeployment(it, true) }
            createdIds.forEach { id ->
                caseDefinitionBuildingBlockLinkRepository.findAllByBuildingBlockDefinitionId(id)
                    .forEach { caseDefinitionBuildingBlockLinkRepository.delete(it) }
                buildingBlockDefinitionRepository.findById(id).ifPresent { buildingBlockDefinitionRepository.delete(it) }
            }
        }
    }

    @Test
    fun `should wait for a case link being created and then refuse the delete`() {
        val id = saveDefinition()
        val linkLocked = CountDownLatch(1)
        val releaseLink = CountDownLatch(1)

        val link = CompletableFuture.runAsync {
            transactionTemplate.executeWithoutResult {
                caseDefinitionBuildingBlockLinkService.createLink(CASE_DEFINITION_ID, linkDto(id))
                linkLocked.countDown()
                releaseLink.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            }
        }
        assertThat(linkLocked.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue()
        val delete = CompletableFuture.runAsync { inTransaction { delete(id) } }

        Thread.sleep(BLOCKED_MILLIS)
        assertThat(delete).isNotDone()
        releaseLink.countDown()
        link.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)

        val failure = causeOf(delete)
        assertThat(failure).isInstanceOf(BuildingBlockDefinitionInUseException::class.java)
        assertThat((failure as BuildingBlockDefinitionInUseException).body.properties!!["references"].toString())
            .contains("type=CASE_LINK")
        assertThat(buildingBlockDefinitionRepository.existsById(id)).isTrue()
    }

    @Test
    fun `should refuse a case link to a version that a running delete removes`() {
        val id = saveDefinition()
        val deleteLocked = CountDownLatch(1)
        val releaseDelete = CountDownLatch(1)

        val delete = CompletableFuture.runAsync {
            transactionTemplate.executeWithoutResult {
                delete(id)
                deleteLocked.countDown()
                releaseDelete.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            }
        }
        assertThat(deleteLocked.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue()
        val link = CompletableFuture.runAsync {
            inTransaction { caseDefinitionBuildingBlockLinkService.createLink(CASE_DEFINITION_ID, linkDto(id)) }
        }

        Thread.sleep(BLOCKED_MILLIS)
        assertThat(link).isNotDone()
        releaseDelete.countDown()
        delete.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)

        assertThat(causeOf(link)).isInstanceOf(NoSuchElementException::class.java)
        assertThat(buildingBlockDefinitionRepository.existsById(id)).isFalse()
        assertThat(caseDefinitionBuildingBlockLinkRepository.findAllByBuildingBlockDefinitionId(id)).isEmpty()
    }

    @Test
    fun `should leave a process link to a version that is gone out of the copy when its process is redeployed`() {
        val processKey = "copy-${UUID.randomUUID().toString().take(8)}"
        val goneId = BuildingBlockDefinitionId.of("gone-${UUID.randomUUID().toString().take(8)}", "1.0.0")
        val firstDeployment = transactionTemplate.execute {
            repositoryService.createDeployment().addString("$processKey.bpmn", callingProcess(processKey, "First")).deploy()
        }!!
        deploymentIds += firstDeployment.id
        val firstProcessDefinitionId = repositoryService.createProcessDefinitionQuery()
            .deploymentId(firstDeployment.id).singleResult()!!.id
        val linkId = UUID.randomUUID()
        transactionTemplate.executeWithoutResult {
            processLinkRepository.save(
                BuildingBlockProcessLink(
                    id = linkId,
                    processDefinitionId = firstProcessDefinitionId,
                    activityId = "callActivity",
                    activityType = ActivityTypeWithEventName.CALL_ACTIVITY_START,
                    buildingBlockDefinitionId = goneId,
                    pluginConfigurationMappings = emptyMap(),
                )
            )
        }
        processLinkIds += linkId

        val failure = runCatching {
            inTransaction {
                runWithoutAuthorization {
                    operatonProcessService.deployFromConfiguration(
                        "$processKey.bpmn",
                        ByteArrayInputStream(callingProcess(processKey, "Second").toByteArray())
                    )
                }
            }
        }.exceptionOrNull()

        assertThat(failure).isNull()
        deploymentIds += repositoryService.createDeploymentQuery().list()
            .filter { repositoryService.createProcessDefinitionQuery().deploymentId(it.id).processDefinitionKey(processKey).count() > 0 }
            .map { it.id }
            .filterNot { it in deploymentIds }
        assertThat(
            processLinkRepository.findAll()
                .filterIsInstance<BuildingBlockProcessLink>()
                .filter { it.buildingBlockDefinitionId == goneId }
                .map { it.id }
        ).containsExactly(linkId)
    }

    private fun callingProcess(processKey: String, name: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                     xmlns:operaton="http://operaton.org/schema/1.0/bpmn"
                     targetNamespace="http://valtimo.nl/test">
          <process id="$processKey" name="$name" isExecutable="true" operaton:historyTimeToLive="1">
            <startEvent id="start" />
            <sequenceFlow id="toCall" sourceRef="start" targetRef="callActivity" />
            <callActivity id="callActivity" calledElement="called-process" />
            <sequenceFlow id="toEnd" sourceRef="callActivity" targetRef="end" />
            <endEvent id="end" />
          </process>
        </definitions>
    """.trimIndent()

    private fun delete(id: BuildingBlockDefinitionId) = runWithoutAuthorization {
        buildingBlockManagementService.delete(id.key, id.versionTag.toString())
    }

    private fun inTransaction(block: () -> Unit) = transactionTemplate.executeWithoutResult { block() }

    private fun causeOf(future: CompletableFuture<Void>): Throwable? = try {
        future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        null
    } catch (exception: ExecutionException) {
        exception.cause
    }

    private fun linkDto(id: BuildingBlockDefinitionId) = CreateCaseDefinitionBuildingBlockLinkDto(
        buildingBlockDefinitionKey = id.key,
        buildingBlockDefinitionVersionTag = id.versionTag.toString(),
    )

    private fun saveDefinition(): BuildingBlockDefinitionId {
        val id = BuildingBlockDefinitionId.of("concurrent-${UUID.randomUUID().toString().take(8)}", "1.0.0")
        transactionTemplate.executeWithoutResult {
            buildingBlockDefinitionRepository.save(
                BuildingBlockDefinition(
                    id = id,
                    name = "Concurrent delete block",
                    description = "description",
                    createdBy = "tester",
                    createdDate = LocalDateTime.now(),
                    basedOnVersionTag = null,
                    final = false
                )
            )
        }
        createdIds += id
        return id
    }

    companion object {
        private val CASE_DEFINITION_ID = CaseDefinitionId.of("bb-case", "1.0.0")
        private const val TIMEOUT_SECONDS = 30L
        private const val BLOCKED_MILLIS = 1000L
    }
}
