package youthoob.shared

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File

/** What a file holds, or null when it is missing or damaged. */
fun File.readJson(): JsonObject? = runCatching { Json.parseToJsonElement(readText()).jsonObject }.getOrNull()

fun JsonObject.value(key: String) = this[key] as? JsonPrimitive
