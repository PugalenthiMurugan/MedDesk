package com.example.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit Room schema migrations for MedDesk.
 * Every schema version increment MUST have an explicit Migration here
 * using ALTER TABLE with safe default values. Never use fallbackToDestructiveMigration().
 */
object RoomMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN recurrence TEXT NOT NULL DEFAULT 'NONE'")
            db.execSQL("ALTER TABLE tasks ADD COLUMN photoPaths TEXT NOT NULL DEFAULT ''")
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN workspace TEXT NOT NULL DEFAULT 'HOSPITAL'")
            db.execSQL("ALTER TABLE contacts ADD COLUMN workspace TEXT NOT NULL DEFAULT 'HOSPITAL'")
            db.execSQL("ALTER TABLE departments ADD COLUMN workspace TEXT NOT NULL DEFAULT 'HOSPITAL'")

            val personalCategories = listOf(
                "Home",
                "Bills & EMIs",
                "Family",
                "Health",
                "Errands"
            )
            personalCategories.forEachIndexed { index, category ->
                db.execSQL(
                    "INSERT OR IGNORE INTO departments (name, isDefault, sortOrder, workspace) VALUES (?, 1, ?, 'PERSONAL')",
                    arrayOf<Any>(category, index)
                )
            }
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS subtasks (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    taskId INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    isCompleted INTEGER NOT NULL DEFAULT 0,
                    sortOrder INTEGER NOT NULL DEFAULT 0,
                    FOREIGN KEY(taskId) REFERENCES tasks(id) ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_subtasks_taskId ON subtasks(taskId)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS quick_notes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    workspace TEXT NOT NULL DEFAULT 'HOSPITAL',
                    title TEXT NOT NULL,
                    content TEXT NOT NULL,
                    isPinned INTEGER NOT NULL DEFAULT 0,
                    createdAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN contactId INTEGER DEFAULT NULL")
            db.execSQL("UPDATE tasks SET contactId = assigneeContactId WHERE assigneeContactId IS NOT NULL")
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_workspace ON tasks(workspace)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_status ON tasks(status)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_dueAtMillis ON tasks(dueAtMillis)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_contactId ON tasks(contactId)")
        }
    }

    val ALL_MIGRATIONS: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6
    )

    fun registeredMigrationCount(): Int = ALL_MIGRATIONS.size
}

