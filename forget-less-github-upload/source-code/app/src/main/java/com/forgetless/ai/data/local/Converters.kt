package com.forgetless.ai.data.local

import androidx.room.TypeConverter
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.ImportanceLevel

class Converters {
    @TypeConverter
    fun fromImportance(value: ImportanceLevel): String = value.name

    @TypeConverter
    fun toImportance(value: String): ImportanceLevel = ImportanceLevel.valueOf(value)

    @TypeConverter
    fun fromEventType(value: EventType): String = value.name

    @TypeConverter
    fun toEventType(value: String): EventType = EventType.valueOf(value)
}
