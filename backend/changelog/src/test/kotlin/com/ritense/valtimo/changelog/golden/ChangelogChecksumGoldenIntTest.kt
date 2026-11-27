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

package com.ritense.valtimo.changelog.golden

import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.ritense.valtimo.BaseIntegrationTest
import com.ritense.valtimo.changelog.domain.ChangesetDeployer
import com.ritense.valtimo.changelog.domain.ChangesetDetails
import com.ritense.valtimo.changelog.repository.ChangesetRepository
import com.ritense.valtimo.changelog.service.ChangelogDeployer
import com.ritense.valtimo.test.golden.GoldenJson
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.core.io.support.PathMatchingResourcePatternResolver

/**
 * A changed checksum makes every existing installation redeploy the file or fail on startup. The corpus holds copies
 * of the role, permission and dashboard files in the repository, plus edge cases for the sorted mapper.
 */
class ChangelogChecksumGoldenIntTest : BaseIntegrationTest() {

    @Autowired
    lateinit var changelogDeployer: ChangelogDeployer

    @Autowired
    lateinit var changesetRepository: ChangesetRepository

    @Test
    fun `config files keep their changelog checksums`() {
        val report = JsonNodeFactory.instance.objectNode()
        PathMatchingResourcePatternResolver().getResources("classpath:checksum-corpus/*.corpus.json")
            .sortedBy { it.filename }
            .forEach { resource ->
                val name = resource.filename!!.removeSuffix(".corpus.json")
                report.put(name, checksum(name, resource.inputStream.bufferedReader().use { it.readText() }))
            }
        inlineCases.forEach { (name, content) -> report.put(name, checksum(name, content)) }

        GoldenJson.assertMatchesGolden(javaClass, "checksums", report.toString())
    }

    private fun checksum(name: String, content: String): String {
        val changesetId = "checksum-golden-$name"
        return try {
            changelogDeployer.deploy(RecordingDeployer(changesetId), "checksum-corpus/$name", content)
            changesetRepository.findById(changesetId).orElseThrow().md5sum
        } catch (e: Exception) {
            "rejected: ${e.javaClass.simpleName}"
        }
    }

    private class RecordingDeployer(private val changesetId: String) : ChangesetDeployer {
        override fun getPath() = "classpath:checksum-corpus/none"
        override fun getChangelogDetails(filename: String, content: String) =
            listOf(ChangesetDetails(changesetId = changesetId, valueToChecksum = content, deploy = {}))
    }

    companion object {
        private val inlineCases = listOf(
            "inline-whitespace-and-crlf" to "{\r\n  \"b\" :  [ 1 ,2 ],\r\n\t\"a\":{}\r\n}\r\n",
            "inline-byte-order-mark" to "\uFEFF{\"a\":1}",
            "inline-trailing-object" to "{\"a\":1} {\"b\":2}",
            "inline-trailing-garbage" to "{\"a\":1} x",
            "inline-duplicate-key" to "{\"a\":1,\"a\":2}",
            "inline-top-level-array" to "[{\"b\":1,\"a\":2}]",
            "inline-empty" to "",
            "inline-invalid" to "{\"a\":",
            "inline-comment" to "{\"a\":1 /* comment */}",
            "inline-single-quotes" to "{'a':1}",
        )
    }
}
