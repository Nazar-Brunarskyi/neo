package dev.neo.features.power

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The whole file from src/test/resources/loe/. */
internal fun fixtureJson(name: String): String {
    val stream = checkNotNull(object {}.javaClass.getResourceAsStream("/loe/$name")) { "Missing fixture $name" }
    return stream.use { it.readBytes().toString(Charsets.UTF_8) }
}

/** The "rawHtml" field of a fixture. */
internal fun fixtureRawHtml(name: String): String =
    checkNotNull(Json.parseToJsonElement(fixtureJson(name)).jsonObject["rawHtml"]) { "No rawHtml in $name" }
        .jsonPrimitive.content
