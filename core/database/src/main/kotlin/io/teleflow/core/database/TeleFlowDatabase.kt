package io.teleflow.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TelegramAccountEntity::class,
        TelegramChannelEntity::class,
        AutomationEntity::class,
        AutomationChannelEntity::class,
        AutomationExecutionEntity::class,
        ProcessedEventEntity::class,
        SavedMatchEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class TeleFlowDatabase : RoomDatabase() {
    abstract fun telegramAccountDao(): TelegramAccountDao
    abstract fun telegramChannelDao(): TelegramChannelDao
    abstract fun automationDao(): AutomationDao
    abstract fun automationExecutionDao(): AutomationExecutionDao
    abstract fun processedEventDao(): ProcessedEventDao
    abstract fun savedMatchDao(): SavedMatchDao

    companion object {
        const val DB_NAME = "teleflow_local.db"

        fun create(context: Context): TeleFlowDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                TeleFlowDatabase::class.java,
                DB_NAME
            )
                .fallbackToDestructiveMigration()
                .build()
    }
}
