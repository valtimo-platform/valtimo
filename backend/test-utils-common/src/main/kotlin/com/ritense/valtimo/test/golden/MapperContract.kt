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

package com.ritense.valtimo.test.golden

import com.fasterxml.jackson.annotation.JsonView
import tools.jackson.databind.JavaType
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.JsonNodeFactory
import tools.jackson.databind.node.MissingNode
import tools.jackson.databind.node.ObjectNode
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.json.asBooleanLenient
import com.ritense.valtimo.contract.json.asDoubleLenient
import com.ritense.valtimo.contract.json.asIntLenient
import com.ritense.valtimo.contract.json.asLongLenient
import com.ritense.valtimo.contract.json.asTextLenient
import com.ritense.valtimo.contract.json.booleanValueLenient
import com.ritense.valtimo.contract.json.decimalValueLenient
import com.ritense.valtimo.contract.json.doubleValueLenient
import com.ritense.valtimo.contract.json.intValueLenient
import com.ritense.valtimo.contract.json.longValueLenient
import com.ritense.valtimo.contract.json.numberOrNull
import com.ritense.valtimo.contract.json.textOrNull
import org.semver4j.Semver
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import java.math.BigDecimal
import java.math.BigInteger
import java.net.URI
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.Period
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Date
import java.util.Locale
import java.util.Optional
import java.util.UUID

/**
 * Runs a fixed set of values through a mapper and reports the JSON it writes, the values it reads, or the
 * exception it throws. Recorded as a golden, this catches mapper default changes that endpoint goldens don't reach.
 */
object MapperContract {

    private val nodes = JsonNodeFactory.instance
    private val reportMapper = JsonMapper()

    private val dateTime = LocalDateTime.of(2024, 1, 2, 3, 4, 5, 678_000_000)

    fun mapperReport(mapper: ObjectMapper): String {
        val report = nodes.objectNode()
        report.set("serialize", serializeReport(mapper))
        report.set("deserialize", deserializeReport(mapper))
        report.set("readTree", readTreeReport(mapper))
        return report.toString()
    }

    fun nodeAccessorReport(): String {
        val report = nodes.objectNode()
        accessorNodes().forEach { (nodeName, node) ->
            val row = report.putObject(nodeName)
            nodeAccessors.forEach { (accessorName, accessor) ->
                row.put(accessorName, outcome { describe(accessor(node)) })
            }
        }
        return report.toString()
    }

    private fun serializeReport(mapper: ObjectMapper): ObjectNode {
        val report = nodes.objectNode()
        serializeCases().forEach { (name, value) -> report.set(name, written { mapper.writeValueAsString(value) }) }
        report.set("view-bean-with-view", written {
            mapper.writerWithView(ContractViews.Public::class.java).writeValueAsString(ContractViewBean())
        })
        return report
    }

    private fun deserializeReport(mapper: ObjectMapper): ObjectNode {
        val report = nodes.objectNode()
        deserializeCases(mapper).forEach { (name, json, type) ->
            report.put(name, outcome { describe(mapper.readValue<Any?>(json, type)) })
        }
        report.put("convert-value-person", outcome {
            describe(mapper.convertValue(mapOf("name" to "Ann", "age" to "7"), ContractPerson::class.java))
        })
        return report
    }

    private fun readTreeReport(mapper: ObjectMapper): ObjectNode {
        val report = nodes.objectNode()
        listOf(
            "empty" to "",
            "blank" to "  ",
            "null" to "null",
            "trailing-object" to """{"a":1} {"b":2}""",
            "trailing-garbage" to "[1] x",
            "duplicate-key" to """{"a":1,"a":2}""",
            "decimal" to "1.10",
            "big-integer" to "12345678901234567890",
            "long" to "3000000000",
            "string" to "\"text\"",
        ).forEach { (name, json) -> report.put(name, outcome { describe(mapper.readTree(json)) }) }
        return report
    }

    private fun serializeCases(): List<Pair<String, Any?>> = listOf(
        "date" to Date.from(dateTime.toInstant(ZoneOffset.UTC)),
        "local-date" to dateTime.toLocalDate(),
        "local-date-time" to dateTime,
        "local-date-time-whole-seconds" to dateTime.withNano(0),
        "local-time" to dateTime.toLocalTime(),
        "zoned-date-time" to ZonedDateTime.of(dateTime, ZoneId.of("Europe/Amsterdam")),
        "zoned-date-time-utc" to ZonedDateTime.of(dateTime, ZoneOffset.UTC),
        "offset-date-time" to OffsetDateTime.of(dateTime, ZoneOffset.ofHours(2)),
        "instant" to dateTime.toInstant(ZoneOffset.UTC),
        "duration" to Duration.ofMinutes(90),
        "period" to Period.ofDays(3),
        "optional" to Optional.of("x"),
        "optional-empty" to Optional.empty<String>(),
        "null" to null,
        "map-with-null" to linkedMapOf("a" to null, "b" to 1),
        "map-with-enum-and-date-keys" to linkedMapOf<Any, String>(ContractColor.RED to "r", LocalDate.of(2024, 1, 2) to "d"),
        "empty-bean" to ContractEmptyBean(),
        "enum" to ContractColor.RED,
        "kotlin-data-class" to ContractPerson("Ann"),
        "java-bean" to ContractCounter(),
        "dates-in-bean" to ContractDates(
            dateTime,
            ZonedDateTime.of(dateTime, ZoneId.of("Europe/Amsterdam")),
            Date.from(dateTime.toInstant(ZoneOffset.UTC)),
            dateTime.toLocalDate(),
            null,
        ),
        "big-decimal" to BigDecimal("1.10"),
        "big-decimal-exponent" to BigDecimal("1E+3"),
        "big-integer" to BigInteger("123456789012345678901234567890"),
        "double" to 1.0,
        "float" to 0.1f,
        "long" to Long.MAX_VALUE,
        "byte-array" to byteArrayOf(1, 2, 3),
        "char" to 'c',
        "uuid" to UUID.fromString("0b5b2f3a-1c4d-4e5f-8a9b-0c1d2e3f4a5b"),
        "uri" to URI.create("https://example.com/a?b=c"),
        "locale" to Locale.of("nl", "NL"),
        "page" to PageImpl(listOf("a", "b"), PageRequest.of(0, 2, Sort.by("name")), 5),
        "sort" to Sort.by(Sort.Order.desc("createdOn"), Sort.Order.asc("name").ignoreCase()),
        "sort-unsorted" to Sort.unsorted(),
        "semver" to Semver("1.2.3-beta+build"),
        "building-block-id" to BuildingBlockDefinitionId("bb", "1.2.3-beta+build"),
        "json-node" to reportMapper.readTree("""{"a":[1,2.5,"x",null,true],"b":{"c":"d"}}"""),
        "pair" to Pair("a", 1),
        "view-bean-without-view" to ContractViewBean(),
    )

    private fun deserializeCases(mapper: ObjectMapper): List<Triple<String, String, JavaType>> {
        val types = mapper.typeFactory
        fun type(clazz: Class<*>) = types.constructType(clazz)
        val person = type(ContractPerson::class.java)
        val counter = type(ContractCounter::class.java)
        val color = type(ContractColor::class.java)
        val stringList = types.constructCollectionType(List::class.java, String::class.java)
        val anyMap = types.constructMapType(Map::class.java, String::class.java, Any::class.java)
        return listOf(
            Triple("date-iso-millis-z", "\"2024-01-02T03:04:05.678Z\"", type(Date::class.java)),
            Triple("date-iso-offset", "\"2024-01-02T03:04:05.678+01:00\"", type(Date::class.java)),
            Triple("date-iso-no-millis", "\"2024-01-02T03:04:05Z\"", type(Date::class.java)),
            Triple("date-plain", "\"2024-01-02\"", type(Date::class.java)),
            Triple("date-number", "1704164645678", type(Date::class.java)),
            Triple("local-date", "\"2024-01-02\"", type(LocalDate::class.java)),
            Triple("local-date-from-date-time", "\"2024-01-02T03:04:05\"", type(LocalDate::class.java)),
            Triple("local-date-empty-string", "\"\"", type(LocalDate::class.java)),
            Triple("local-date-time", "\"2024-01-02T03:04:05.678\"", type(LocalDateTime::class.java)),
            Triple("local-date-time-z", "\"2024-01-02T03:04:05.678Z\"", type(LocalDateTime::class.java)),
            Triple("local-date-time-array", "[2024,1,2,3,4,5]", type(LocalDateTime::class.java)),
            Triple("local-time", "\"03:04:05\"", type(LocalTime::class.java)),
            Triple("zoned-date-time-region", "\"2024-01-02T03:04:05.678+01:00[Europe/Amsterdam]\"", type(ZonedDateTime::class.java)),
            Triple("zoned-date-time-z", "\"2024-01-02T03:04:05.678Z\"", type(ZonedDateTime::class.java)),
            Triple("offset-date-time", "\"2024-01-02T03:04:05+02:00\"", type(OffsetDateTime::class.java)),
            Triple("instant", "\"2024-01-02T03:04:05.678Z\"", type(Instant::class.java)),
            Triple("instant-seconds-fraction", "1704164645.678", type(Instant::class.java)),
            Triple("instant-millis", "1704164645678", type(Instant::class.java)),
            Triple("duration", "\"PT1H30M\"", type(Duration::class.java)),
            Triple("duration-number", "90", type(Duration::class.java)),
            Triple("optional", "\"x\"", types.constructReferenceType(Optional::class.java, type(String::class.java))),
            Triple("optional-null", "null", types.constructReferenceType(Optional::class.java, type(String::class.java))),
            Triple("person", """{"name":"Ann"}""", person),
            Triple("person-unknown-property", """{"name":"Ann","unknown":1}""", person),
            Triple("person-missing-required", """{"age":1}""", person),
            Triple("person-null-required", """{"name":null}""", person),
            Triple("person-null-with-default", """{"name":"Ann","age":null}""", person),
            Triple("person-null-list", """{"name":"Ann","tags":null}""", person),
            Triple("person-trailing-object", """{"name":"Ann"} {"name":"Bob"}""", person),
            Triple("person-trailing-garbage", """{"name":"Ann"}x""", person),
            Triple("person-single-value-as-list", """{"name":"Ann","tags":"one"}""", person),
            Triple("person-empty-string", "\"\"", person),
            Triple("person-number-as-string", """{"name":"Ann","age":"7"}""", person),
            Triple("person-float-as-int", """{"name":"Ann","age":7.5}""", person),
            Triple("person-duplicate-key", """{"name":"Ann","name":"Bob"}""", person),
            Triple("person-in-array", """[{"name":"Ann"}]""", person),
            Triple("person-number-as-name", """{"name":42}""", person),
            Triple("counter-null-primitive", """{"count":null}""", counter),
            Triple("counter-number-as-string", """{"count":"3"}""", counter),
            Triple("counter-boolean-as-int", """{"count":true}""", counter),
            Triple("counter-unknown-property", """{"count":1,"unknown":2}""", counter),
            Triple("empty-bean", "{}", type(ContractEmptyBean::class.java)),
            Triple("enum", "\"GREEN\"", color),
            Triple("enum-lowercase", "\"green\"", color),
            Triple("enum-unknown", "\"BLUE\"", color),
            Triple("enum-empty-string", "\"\"", color),
            Triple("enum-index", "1", color),
            Triple("int-from-string", "\"42\"", type(Int::class.javaPrimitiveType!!)),
            Triple("int-from-null", "null", type(Int::class.javaPrimitiveType!!)),
            Triple("int-from-float", "1.9", type(Int::class.javaPrimitiveType!!)),
            Triple("int-overflow", "3000000000", type(Int::class.javaPrimitiveType!!)),
            Triple("integer-from-empty-string", "\"\"", type(Int::class.javaObjectType)),
            Triple("integer-from-boolean", "true", type(Int::class.javaObjectType)),
            Triple("boolean-from-string", "\"true\"", type(Boolean::class.javaObjectType)),
            Triple("boolean-from-int", "1", type(Boolean::class.javaObjectType)),
            Triple("double-from-string", "\"1.5\"", type(Double::class.javaObjectType)),
            Triple("string-from-number", "42", type(String::class.java)),
            Triple("string-from-boolean", "true", type(String::class.java)),
            Triple("string-from-object", "{}", type(String::class.java)),
            Triple("string-from-array", "[\"a\"]", type(String::class.java)),
            Triple("big-decimal", "1.10", type(BigDecimal::class.java)),
            Triple("list-single-value", "\"a\"", stringList),
            Triple("list-null-element", "[\"a\",null]", stringList),
            Triple("map", """{"a":1,"b":null}""", anyMap),
            Triple("map-number-types", """{"i":1,"l":3000000000,"d":1.5,"b":12345678901234567890}""", anyMap),
            Triple("untyped-object", """{"a":[1,{"b":2}]}""", type(Any::class.java)),
            Triple("building-block-id", """{"key":"bb","versionTag":"1.2.3"}""", type(BuildingBlockDefinitionId::class.java)),
            Triple("json-node-from-null", "null", type(JsonNode::class.java)),
            Triple("object-node-from-array", "[1]", type(ObjectNode::class.java)),
        )
    }

    private fun accessorNodes(): List<Pair<String, JsonNode>> = listOf(
        "text" to nodes.textNode("x"),
        "text-number" to nodes.textNode("42"),
        "text-boolean" to nodes.textNode("true"),
        "text-empty" to nodes.textNode(""),
        "int" to nodes.numberNode(7),
        "long" to nodes.numberNode(3_000_000_000L),
        "double" to nodes.numberNode(1.5),
        "decimal" to nodes.numberNode(BigDecimal("1.10")),
        "boolean" to nodes.booleanNode(true),
        "null" to nodes.nullNode(),
        "missing" to MissingNode.getInstance(),
        "object" to nodes.objectNode().put("a", 1),
        "array" to nodes.arrayNode().add(1),
    )

    // Names are the Jackson 2 accessors; the lenient helpers must behave like them.
    private val nodeAccessors: List<Pair<String, (JsonNode) -> Any?>> = listOf(
        "textValue" to { it.textOrNull() },
        "asText" to { it.asTextLenient() },
        "asText(default)" to { it.asTextLenient("default") },
        "intValue" to { it.intValueLenient() },
        "asInt" to { it.asIntLenient() },
        "asInt(5)" to { it.asIntLenient(5) },
        "longValue" to { it.longValueLenient() },
        "asLong" to { it.asLongLenient() },
        "doubleValue" to { it.doubleValueLenient() },
        "asDouble" to { it.asDoubleLenient() },
        "decimalValue" to { it.decimalValueLenient() },
        "numberValue" to { it.numberOrNull() },
        "booleanValue" to { it.booleanValueLenient() },
        "asBoolean" to { it.asBooleanLenient() },
        "asBoolean(true)" to { it.asBooleanLenient(true) },
        "isTextual" to { it.isString },
        "isNumber" to { it.isNumber },
        "isNull" to { it.isNull },
        "isMissingNode" to { it.isMissingNode },
        "isEmpty" to { it.isEmpty },
        "size" to { it.size() },
        "get(a)" to { it.get("a") },
        "get(0)" to { it.get(0) },
        "path(a)" to { it.path("a") },
        "at(/a)" to { it.at("/a") },
        "toString" to { it.toString() },
    )

    private fun written(write: () -> String): JsonNode =
        try {
            val json = write()
            val parsed = reportMapper.readTree(json)
            if (parsed.isContainer) parsed else nodes.textNode(json)
        } catch (e: Exception) {
            nodes.textNode(rejected(e))
        }

    private fun outcome(read: () -> String): String =
        try {
            read()
        } catch (e: Exception) {
            rejected(e)
        }

    private fun rejected(e: Exception) = "rejected: ${e.javaClass.simpleName}"

    private fun describe(value: Any?): String = when (value) {
        null -> "null"
        is JsonNode -> "${value.nodeType}${value.numberType()?.let { "/$it" } ?: ""}($value)"
        is Date -> "Date(${value.toInstant()})"
        is ByteArray -> "ByteArray(${value.contentToString()})"
        is Optional<*> -> "Optional(${describe(value.orElse(null))})"
        is Map<*, *> -> value.entries.joinToString(", ", "{", "}") { (k, v) -> "${describe(k)}=${describe(v)}" }
        is Collection<*> -> value.joinToString(", ", "[", "]") { describe(it) }
        else -> "${value.javaClass.simpleName}($value)"
    }
}

data class ContractPerson(
    val name: String,
    val age: Int = 42,
    val nickname: String? = null,
    val tags: List<String> = emptyList(),
)

class ContractCounter {
    var count: Int = 0
    var label: String? = null
    override fun toString() = "ContractCounter(count=$count, label=$label)"
}

class ContractEmptyBean {
    override fun toString() = "ContractEmptyBean"
}

enum class ContractColor { RED, GREEN }

class ContractViews {
    interface Public
}

class ContractViewBean(
    @get:JsonView(ContractViews.Public::class)
    val shown: String = "shown",
    val hidden: String = "hidden",
)

data class ContractDates(
    val localDateTime: LocalDateTime,
    val zonedDateTime: ZonedDateTime,
    val date: Date,
    val localDate: LocalDate,
    val missing: LocalDate?,
)
