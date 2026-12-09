package dev.brahmkshatriya.echo.extension.spotify

import kotlinx.serialization.json.Json as KotlinJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Diagnostic only. No raw fields, field values, or URLs are retained or logged. */
internal object CanvasResponseShape {
    enum class State(val label: String) {
        MISSING("missing"), NULL("null"), OBJECT("object"), ARRAY("array"),
        STRING("string"), PRIMITIVE("primitive"), INVALID("invalid_json"),
        TOO_LARGE("too_large"), NOT_INSPECTED("not_inspected")
    }

    data class Result(
        val root: State,
        val data: State = State.NOT_INSPECTED,
        val trackUnion: State = State.NOT_INSPECTED,
        val canvas: State = State.NOT_INSPECTED,
        val alternateCanvasFields: Int = 0,
        val scanLimited: Boolean = false,
    ) {
        fun describe(): String = "root=${root.label}; data=${data.label}; " +
            "trackUnion=${trackUnion.label}; canvas=${canvas.label}; " +
            "alternateCanvasFields=$alternateCanvasFields; scanLimited=$scanLimited"
    }

    private fun state(value: JsonElement?): State = when (value) {
        null -> State.MISSING
        JsonNull -> State.NULL
        is JsonObject -> State.OBJECT
        is JsonArray -> State.ARRAY
        is JsonPrimitive -> if (value.isString) State.STRING else State.PRIMITIVE
    }

    fun inspect(raw: String): Result {
        // This is a second, local parse of the existing successful response only.
        if (raw.length > 131_072) return Result(State.TOO_LARGE, scanLimited = true)
        val root = try { KotlinJson.parseToJsonElement(raw) }
        catch (_: Exception) { return Result(State.INVALID) }
        val data = (root as? JsonObject)?.get("data")
        val track = (data as? JsonObject)?.get("trackUnion")
        val canvas = (track as? JsonObject)?.get("canvas")
        var budget = 512
        var alternate = 0
        var limited = false
        fun visit(node: JsonElement, depth: Int) {
            if (budget <= 0 || depth > 8) { limited = true; return }
            budget--
            when (node) {
                is JsonObject -> for ((key, value) in node) {
                    if (budget <= 0) { limited = true; break }
                    // Count only; never output unknown field names or values.
                    if (key.contains("canvas", ignoreCase = true) && !(node === track && key == "canvas")) alternate++
                    visit(value, depth + 1)
                }
                is JsonArray -> for (value in node) {
                    if (budget <= 0) { limited = true; break }
                    visit(value, depth + 1)
                }
                else -> Unit
            }
        }
        visit(root, 0)
        return Result(state(root),
            if (root is JsonObject) state(data) else State.NOT_INSPECTED,
            if (data is JsonObject) state(track) else State.NOT_INSPECTED,
            if (track is JsonObject) state(canvas) else State.NOT_INSPECTED,
            alternate, limited)
    }
}
