package ru.potolki.draw.document.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The app's local SQLite database (Room). One file on the device, transactional, indexed.
 */
@Database(
    entities = [ClientEntity::class, OrderEntity::class, CeilingEntity::class, MetaEntity::class],
    version = 2,
    exportSchema = false,
)
internal abstract class AppDatabase : RoomDatabase() {
    abstract fun clientDao(): ClientDao
    abstract fun orderDao(): OrderDao
    abstract fun ceilingDao(): CeilingDao
    abstract fun metaDao(): MetaDao

    companion object {
        /** v2 adds the «архив» flag to orders; existing rows stay active. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE orders ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "potolki.db",
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
