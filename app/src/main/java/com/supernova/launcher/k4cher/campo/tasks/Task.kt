package com.supernova.launcher.k4cher.campo.tasks

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate
import java.time.LocalTime

// k4cher CAMPO: one task of "para hoy". Shaped for a later sync with the
// Centralita and Obsidian: a stable uuid, a last-change time to settle
// which side wins, and deletions kept as tombstones (deleted = true) so a
// removal can travel too. Dates and times are ISO strings on disk. With the
// Centralita (TaskSync): remoteId is the task's id in the vault once it has
// one, and dirty marks a local change the Centralita has not taken yet.
@Serializable
data class Task(
    val id: String,
    val title: String,
    @Serializable(with = LocalDateIso::class) val date: LocalDate,
    @Serializable(with = LocalTimeIso::class) val time: LocalTime? = null,
    val done: Boolean = false,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val remoteId: String? = null,
    val dirty: Boolean = false
)

internal object LocalDateIso : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("k4cher.LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

internal object LocalTimeIso : KSerializer<LocalTime> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("k4cher.LocalTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalTime = LocalTime.parse(decoder.decodeString())
}
