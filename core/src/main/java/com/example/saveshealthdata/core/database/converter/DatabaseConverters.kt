package com.example.saveshealthdata.core.database.converter

import androidx.room.TypeConverter
import com.example.saveshealthdata.core.database.entity.LifecycleState
import com.example.saveshealthdata.core.database.entity.SourceType
import com.example.saveshealthdata.core.database.entity.SyncStatus

class DatabaseConverters {
    @TypeConverter fun sourceType(value: SourceType) = value.name
    @TypeConverter fun sourceType(value: String): SourceType = SourceType.valueOf(value)
    @TypeConverter fun syncStatus(value: SyncStatus) = value.name
    @TypeConverter fun syncStatus(value: String): SyncStatus = SyncStatus.valueOf(value)
    @TypeConverter fun lifecycleState(value: LifecycleState) = value.name
    @TypeConverter fun lifecycleState(value: String): LifecycleState = LifecycleState.valueOf(value)
}
