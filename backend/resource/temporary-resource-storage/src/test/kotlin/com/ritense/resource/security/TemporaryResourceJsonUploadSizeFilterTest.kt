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

package com.ritense.resource.security

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse

/** The buffering and refusal itself is covered by `RequestBodySizeLimitFilterTest` in the contract module. */
class TemporaryResourceJsonUploadSizeFilterTest {

    private val maxFileSizeInBytes = 3_000L
    private val limit = (4_000 + TemporaryResourceJsonUploadSizeFilter.ENVELOPE_BYTES).toInt()
    private val filter = TemporaryResourceJsonUploadSizeFilter(maxFileSizeInBytes)

    @Test
    fun `the cap is the base64 length of the file size plus the envelope`() {
        assertThat(TemporaryResourceJsonUploadSizeFilter.base64Length(0)).isZero()
        assertThat(TemporaryResourceJsonUploadSizeFilter.base64Length(1)).isEqualTo(4)
        assertThat(TemporaryResourceJsonUploadSizeFilter.base64Length(3)).isEqualTo(4)
        assertThat(TemporaryResourceJsonUploadSizeFilter.base64Length(4)).isEqualTo(8)
        assertThat(TemporaryResourceJsonUploadSizeFilter.base64Length(maxFileSizeInBytes)).isEqualTo(4_000)
    }

    @Test
    fun `a json upload exactly at the cap passes, one byte more is refused`() {
        val atCap = MockFilterChain()
        filter.doFilter(request(ByteArray(limit)), MockHttpServletResponse(), atCap)
        assertThat(atCap.request).isNotNull()

        val overCap = MockFilterChain()
        val response = MockHttpServletResponse()
        filter.doFilter(request(ByteArray(limit + 1)), response, overCap)
        assertThat(overCap.request).isNull()
        assertThat(response.status).isEqualTo(413)
    }

    @Test
    fun `a json content type with a charset is capped too`() {
        val response = MockHttpServletResponse()
        filter.doFilter(request(ByteArray(limit + 1), contentType = "application/json;charset=UTF-8"), response, MockFilterChain())
        assertThat(response.status).isEqualTo(413)
    }

    @Test
    fun `multipart uploads are left to the multipart limits`() {
        val chain = MockFilterChain()
        val request = request(ByteArray(limit * 2), contentType = "multipart/form-data; boundary=x")

        filter.doFilter(request, MockHttpServletResponse(), chain)

        assertThat(chain.request).isSameAs(request)
    }

    @Test
    fun `other paths and methods are left alone`() {
        val otherPath = request(ByteArray(limit * 2), path = "/api/v1/document")
        val otherPathChain = MockFilterChain()
        filter.doFilter(otherPath, MockHttpServletResponse(), otherPathChain)
        assertThat(otherPathChain.request).isSameAs(otherPath)

        val otherMethod = request(ByteArray(limit * 2), method = "PUT")
        val otherMethodChain = MockFilterChain()
        filter.doFilter(otherMethod, MockHttpServletResponse(), otherMethodChain)
        assertThat(otherMethodChain.request).isSameAs(otherMethod)
    }

    private fun request(
        body: ByteArray,
        path: String = "/api/v1/resource/temp",
        method: String = "POST",
        contentType: String = "application/json",
    ) = MockHttpServletRequest(method, path).apply {
        servletPath = path
        this.contentType = contentType
        characterEncoding = "UTF-8"
        setContent(body)
    }
}
