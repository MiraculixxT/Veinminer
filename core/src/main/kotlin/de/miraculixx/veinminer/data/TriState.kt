package de.miraculixx.veinminer.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

/**
 * Generic condition requirement.
 * OFF: condition is ignored, ON: condition must be true, INVERTED: condition must be false
 */
@Serializable(with = TriStateSerializer::class)
enum class TriState {
    OFF,
    ON,
    INVERTED;

    fun allows(condition: Boolean) = when (this) {
        OFF -> true
        ON -> condition
        INVERTED -> !condition
    }

    override fun toString() = name.lowercase()

    companion object {
        fun parse(raw: String): TriState? = when (raw.lowercase()) {
            "true" -> ON
            "false" -> OFF
            else -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        }
    }
}

/** Accepts legacy boolean values (true -> on, false -> off) */
object TriStateSerializer : KSerializer<TriState> {
    override val descriptor = PrimitiveSerialDescriptor("TriState", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: TriState) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): TriState {
        val raw = if (decoder is JsonDecoder) decoder.decodeJsonElement().jsonPrimitive.content else decoder.decodeString()
        return TriState.parse(raw) ?: TriState.OFF
    }
}
