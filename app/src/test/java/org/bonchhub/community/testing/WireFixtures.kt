package org.bonchhub.community.testing

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json

val wireJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

fun wireFixture(name: String): String =
    checkNotNull(Fixtures::class.java.classLoader?.getResourceAsStream(name)) {
        "missing fixture $name"
    }.bufferedReader().use { it.readText() }

fun <T> wirePayload(serializer: DeserializationStrategy<T>, name: String): T =
    wireJson.decodeFromString(serializer, wireFixture(name))

private object Fixtures
