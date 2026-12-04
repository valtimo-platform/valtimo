/*
 * Copyright 2015-2024 Ritense BV, the Netherlands.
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

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.http.codec.CodecCustomizer
import org.springframework.boot.http.codec.autoconfigure.CodecsAutoConfiguration
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration
import org.springframework.boot.restclient.RestTemplateBuilder
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration
import org.springframework.boot.restclient.autoconfigure.RestTemplateAutoConfiguration
import org.springframework.boot.test.context.runner.WebApplicationContextRunner
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.ResolvableType
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.http.codec.DecoderHttpMessageReader
import org.springframework.http.codec.EncoderHttpMessageWriter
import org.springframework.http.codec.json.JacksonJsonDecoder
import org.springframework.http.codec.json.JacksonJsonEncoder
import org.springframework.http.codec.ClientCodecConfigurer
import org.springframework.http.converter.HttpMessageConverter
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode
import java.util.Date
import kotlin.test.assertIs
import kotlin.test.assertSame

class JacksonConvertersTest {

    private lateinit var originalMapper: ObjectMapper

    private val contextRunner = WebApplicationContextRunner()
        .withInitializer { context ->
            JacksonDefaultsEnvironmentPostProcessor().postProcessEnvironment(context.environment, SpringApplication())
        }
        .withConfiguration(
            AutoConfigurations.of(
                JacksonAutoConfiguration::class.java,
                HttpMessageConvertersAutoConfiguration::class.java,
                CodecsAutoConfiguration::class.java,
                WebMvcAutoConfiguration::class.java,
                RestTemplateAutoConfiguration::class.java,
                RestClientAutoConfiguration::class.java,
            )
        )
        .withUserConfiguration(MapperSingletonAutoConfiguration::class.java, CustomizerConfiguration::class.java)
        .withPropertyValues("spring.jackson.time-zone=UTC")

    @BeforeEach
    fun saveMapperSingleton() {
        originalMapper = MapperSingleton.get()
    }

    @AfterEach
    fun restoreMapperSingleton() {
        MapperSingleton.set(originalMapper)
    }

    @Test
    fun `MVC writes JSON with one converter on the context mapper`() {
        contextRunner.run { context ->
            val converters = context.getBean(RequestMappingHandlerAdapter::class.java).messageConverters

            assertOneJsonConverter(converters, context.getBean(JsonMapper::class.java))
        }
    }

    @Test
    fun `RestTemplate writes JSON with one converter on the context mapper`() {
        contextRunner.run { context ->
            val converters = context.getBean(RestTemplateBuilder::class.java).build().messageConverters

            assertOneJsonConverter(converters, context.getBean(JsonMapper::class.java))
        }
    }

    @Test
    fun `RestClient sends JSON written by the context mapper`() {
        contextRunner.run { context ->
            val mapper = context.getBean(JsonMapper::class.java)
            val builder = context.getBean(RestClient.Builder::class.java)
            val server = MockRestServiceServer.bindTo(builder).build()
            val body = mapOf("date" to Date(0), "node" to mapper.createObjectNode().put("a", 1))
            server.expect(requestTo("http://example.test/"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(mapper.writeValueAsString(body)))
                .andRespond(withSuccess())

            builder.build().post().uri("http://example.test/").contentType(APPLICATION_JSON).body(body)
                .retrieve().toBodilessEntity()

            server.verify()
        }
    }

    @Test
    fun `WebClient encodes and decodes JSON with the context mapper`() {
        contextRunner.run { context ->
            val configurer = ClientCodecConfigurer.create()
            context.getBeanProvider(CodecCustomizer::class.java).orderedStream().forEach { it.customize(configurer) }
            val nodeType = ResolvableType.forClass(ObjectNode::class.java)

            val writer = configurer.writers.first { it.canWrite(nodeType, APPLICATION_JSON) }
            val encoder = assertIs<JacksonJsonEncoder>(assertIs<EncoderHttpMessageWriter<*>>(writer).encoder)
            val reader = configurer.readers.first { it.canRead(nodeType, APPLICATION_JSON) }
            val decoder = assertIs<JacksonJsonDecoder>(assertIs<DecoderHttpMessageReader<*>>(reader).decoder)

            assertSame(context.getBean(JsonMapper::class.java), encoder.mapper)
            assertSame(context.getBean(JsonMapper::class.java), decoder.mapper)
        }
    }

    @Test
    fun `the context mapper writes dates in Valtimo's format`() {
        contextRunner.run { context ->
            assertThat(context.getBean(JsonMapper::class.java).writeValueAsString(Date(0)))
                .isEqualTo("\"1970-01-01T00:00:00.000Z\"")
        }
    }

    private fun assertOneJsonConverter(converters: List<HttpMessageConverter<*>>, mapper: JsonMapper) {
        val jackson = converters.filterIsInstance<JacksonJsonHttpMessageConverter>()
        assertThat(jackson).hasSize(1)
        assertThat(jackson.single().mapper).isSameAs(mapper)
        assertThat(converters.first { it.canWrite(Map::class.java, APPLICATION_JSON) }).isSameAs(jackson.single())
        assertThat(converters.map { it.javaClass.name }).noneMatch { it.contains("Jackson2") }
    }

    @Configuration
    class CustomizerConfiguration {
        @Bean
        fun valtimoJsonMapperBuilderCustomizer() = MapperSingleton.customizer
    }
}
