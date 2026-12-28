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

@file:JvmName("JsonNodes")

package com.ritense.valtimo.contract.json

import tools.jackson.databind.JsonNode
import java.math.BigDecimal

/*
 * Jackson 2's JsonNode accessors returned a default for a node of the wrong type. Jackson 3's throw. These keep the
 * Jackson 2 behaviour; MapperContractGoldenTest checks them against Jackson 2 itself.
 */

/** Jackson 2 `textValue()`: the text of a string node, otherwise null. */
fun JsonNode.textOrNull(): String? = if (isString) stringValue() else null

/** Jackson 2 `asText()`: a value node as text, `"null"` for a null node, `""` for anything else. */
fun JsonNode.asTextLenient(): String = when {
    isNull -> "null"
    isValueNode -> asString()
    else -> ""
}

/** Jackson 2 `asText(defaultValue)`: [defaultValue] for a null or missing node, `""` for a container. */
@JvmName("asTextLenientOrDefault")
fun JsonNode.asTextLenient(defaultValue: String): String = if (isNull || isMissingNode) defaultValue else valueText()

/** Jackson 2 `asText(defaultValue)` with a nullable default. */
fun JsonNode.asTextLenient(defaultValue: String?): String? = if (isNull || isMissingNode) defaultValue else valueText()

private fun JsonNode.valueText(): String = if (isValueNode) asString() else ""

/** Jackson 2 `asInt(defaultValue)`: numbers truncate, text parses, booleans are 1 or 0. */
@JvmOverloads
fun JsonNode.asIntLenient(defaultValue: Int = 0): Int = when {
    isNumber -> numberValue().toInt()
    isBoolean -> if (booleanValue()) 1 else 0
    isString -> parseInt(stringValue(), defaultValue)
    else -> defaultValue
}

/** Jackson 2 `asLong(defaultValue)`: numbers truncate, text parses, booleans are 1 or 0. */
@JvmOverloads
fun JsonNode.asLongLenient(defaultValue: Long = 0L): Long = when {
    isNumber -> numberValue().toLong()
    isBoolean -> if (booleanValue()) 1L else 0L
    isString -> parseLong(stringValue(), defaultValue)
    else -> defaultValue
}

/** Jackson 2 `asDouble(defaultValue)`: text parses, booleans are 1.0 or 0.0. */
@JvmOverloads
fun JsonNode.asDoubleLenient(defaultValue: Double = 0.0): Double = when {
    isNumber -> numberValue().toDouble()
    isBoolean -> if (booleanValue()) 1.0 else 0.0
    isString -> parseDouble(stringValue(), defaultValue)
    else -> defaultValue
}

/** Jackson 2 `asBoolean(defaultValue)`: `"true"`/`"false"` text, and integers other than 0, count. */
@JvmOverloads
fun JsonNode.asBooleanLenient(defaultValue: Boolean = false): Boolean = when {
    isBoolean -> booleanValue()
    isIntegralNumber -> numberValue().toLong() != 0L || (isBigInteger && bigIntegerValue().signum() != 0)
    isString -> when (stringValue().trim()) {
        "true" -> true
        "false" -> false
        else -> defaultValue
    }
    else -> defaultValue
}

/** Jackson 2 `intValue()`: the number truncated, otherwise 0. */
fun JsonNode.intValueLenient(): Int = if (isNumber) numberValue().toInt() else 0

/** Jackson 2 `longValue()`: the number truncated, otherwise 0. */
fun JsonNode.longValueLenient(): Long = if (isNumber) numberValue().toLong() else 0L

/** Jackson 2 `doubleValue()`: the number, otherwise 0.0. */
fun JsonNode.doubleValueLenient(): Double = if (isNumber) numberValue().toDouble() else 0.0

/** Jackson 2 `decimalValue()`: the number, otherwise zero. */
fun JsonNode.decimalValueLenient(): BigDecimal = if (isNumber) decimalValue() else BigDecimal.ZERO

/** Jackson 2 `numberValue()`: the number, otherwise null. */
fun JsonNode.numberOrNull(): Number? = if (isNumber) numberValue() else null

/** Jackson 2 `booleanValue()`: the boolean, otherwise false. */
fun JsonNode.booleanValueLenient(): Boolean = isBoolean && booleanValue()

private fun parseInt(text: String, defaultValue: Int): Int {
    val value = text.trim()
    if (value.isEmpty()) return defaultValue
    if (!isInteger(value)) return value.toDoubleOrNull()?.toInt() ?: defaultValue
    return value.removePrefix("+").toIntOrNull() ?: defaultValue
}

private fun parseLong(text: String, defaultValue: Long): Long {
    val value = text.trim()
    if (value.isEmpty()) return defaultValue
    if (!isInteger(value)) return value.toDoubleOrNull()?.toLong() ?: defaultValue
    return value.removePrefix("+").toLongOrNull() ?: defaultValue
}

private fun parseDouble(text: String, defaultValue: Double): Double =
    text.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull() ?: defaultValue

private fun isInteger(value: String): Boolean {
    val digits = value.removePrefix("+").removePrefix("-")
    return digits.isNotEmpty() && digits.all { it in '0'..'9' }
}
