package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.TaskOwnership
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import java.util.Calendar

@Database(
    entities = [
        TaskEntity::class,
        FollowUpNoteEntity::class,
        ContactEntity::class,
        DepartmentEntity::class,
        SubtaskEntity::class,
        QuickNoteEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun followUpNoteDao(): FollowUpNoteDao
    abstract fun contactDao(): ContactDao
    abstract fun departmentDao(): DepartmentDao
    abstract fun subtaskDao(): SubtaskDao
    abstract fun quickNoteDao(): QuickNoteDao

    companion object {
        val DEFAULT_DEPARTMENTS = listOf(
            "ICU",
            "OPD",
            "Pharmacy",
            "Biomedical",
            "Maintenance",
            "Billing",
            "HR",
            "Housekeeping",
            "Vendors"
        )

        val DEFAULT_PERSONAL_CATEGORIES = listOf(
            "Home",
            "Bills & EMIs",
            "Family",
            "Health",
            "Errands"
        )

        fun build(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "hosp_admin_diary.db"
            )
                .addMigrations(*RoomMigrations.ALL_MIGRATIONS)
                .addCallback(SeedCallback())
                .build()
        }

        private class SeedCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                seedInitialData(db)
            }
        }

        fun seedInitialData(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()

            // 1a. Seed default Hospital departments
            DEFAULT_DEPARTMENTS.forEachIndexed { index, deptName ->
                val cv = ContentValues().apply {
                    put("name", deptName)
                    put("isDefault", 1)
                    put("sortOrder", index)
                    put("workspace", "HOSPITAL")
                }
                db.insert("departments", SQLiteDatabase.CONFLICT_IGNORE, cv)
            }

            // 1b. Seed default Personal categories
            DEFAULT_PERSONAL_CATEGORIES.forEachIndexed { index, categoryName ->
                val cv = ContentValues().apply {
                    put("name", categoryName)
                    put("isDefault", 1)
                    put("sortOrder", index)
                    put("workspace", "PERSONAL")
                }
                db.insert("departments", SQLiteDatabase.CONFLICT_IGNORE, cv)
            }

            // 2. Seed 2 realistic sample Hospital contacts (no patient data)
            val contact1Id = db.insert(
                "contacts",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("name", "Ramesh Nair")
                    put("roleOrDepartment", "Senior Biomedical Engineer • Biomedical")
                    put("phone", "+919845012345")
                    put("email", "ramesh.nair@hospitalops.org")
                    put("createdAtMillis", now - 86_400_000L * 5)
                    put("workspace", "HOSPITAL")
                }
            )

            val contact2Id = db.insert(
                "contacts",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("name", "Priya Menon")
                    put("roleOrDepartment", "Pharmacy Operations Lead • Pharmacy")
                    put("phone", "+919845067890")
                    put("email", "priya.menon@hospitalops.org")
                    put("createdAtMillis", now - 86_400_000L * 4)
                    put("workspace", "HOSPITAL")
                }
            )

            // 3. Seed 3 realistic operational Hospital tasks (no patient medical data)
            val twoHoursAgo = now - (2 * 60 * 60 * 1000L)
            val twoHoursLater = now + (2 * 60 * 60 * 1000L)
            val tomorrowMorning = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 10)
                set(Calendar.MINUTE, 30)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val task1Id = db.insert(
                "tasks",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("ticketId", "MED-101")
                    put("title", "Calibrate ICU Ventilator Backup Units (Bay 3 & 4)")
                    put(
                        "notes",
                        "Verify preventive maintenance stickers, flow sensor calibration logs, and sign off biomedical readiness sheet before evening shift handover."
                    )
                    put("ownership", TaskOwnership.ASSIGNED.name)
                    put("department", "Biomedical")
                    put("priority", TaskPriority.URGENT.name)
                    put("status", TaskStatus.IN_PROGRESS.name)
                    put("dueAtMillis", twoHoursAgo)
                    put("assigneeContactId", contact1Id)
                    put("contactId", contact1Id)
                    put("assigneeName", "Ramesh Nair")
                    put("assigneePhone", "+919845012345")
                    put("assigneeEmail", "ramesh.nair@hospitalops.org")
                    put("reminderEnabled", 0)
                    put("createdAtMillis", now - 86_400_000L)
                    put("updatedAtMillis", now - 3_600_000L)
                    putNull("completedAtMillis")
                    put("recurrence", "NONE")
                    put("photoPaths", "")
                    put("workspace", "HOSPITAL")
                }
            )

            db.insert(
                "tasks",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("ticketId", "MED-102")
                    put("title", "Approve Monthly Oxygen Cylinder Vendor PO & Invoice")
                    put(
                        "notes",
                        "Cross-check manifold room delivery challans against monthly bulk medical oxygen PO #PO-4418 and release finance approval."
                    )
                    put("ownership", TaskOwnership.MY_TASK.name)
                    put("department", "Vendors")
                    put("priority", TaskPriority.HIGH.name)
                    put("status", TaskStatus.PENDING.name)
                    put("dueAtMillis", twoHoursLater)
                    putNull("assigneeContactId")
                    putNull("contactId")
                    put("assigneeName", "MedGas Supply Desk")
                    put("assigneePhone", "+919845099887")
                    put("assigneeEmail", "billing@medgassupply.example")
                    put("reminderEnabled", 1)
                    put("createdAtMillis", now - 43_200_000L)
                    put("updatedAtMillis", now - 7_200_000L)
                    putNull("completedAtMillis")
                    put("recurrence", "MONTHLY")
                    put("photoPaths", "")
                    put("workspace", "HOSPITAL")
                }
            )

            db.insert(
                "tasks",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("ticketId", "MED-103")
                    put("title", "Restock OPD Emergency Crash Cart Seal Kits")
                    put(
                        "notes",
                        "Confirm tamper-evident lock tags and non-expired emergency consumables inventory checklist for Ground Floor OPD bays."
                    )
                    put("ownership", TaskOwnership.ASSIGNED.name)
                    put("department", "Pharmacy")
                    put("priority", TaskPriority.NORMAL.name)
                    put("status", TaskStatus.TO_DO.name)
                    put("dueAtMillis", tomorrowMorning)
                    put("assigneeContactId", contact2Id)
                    put("contactId", contact2Id)
                    put("assigneeName", "Priya Menon")
                    put("assigneePhone", "+919845067890")
                    put("assigneeEmail", "priya.menon@hospitalops.org")
                    put("reminderEnabled", 1)
                    put("createdAtMillis", now - 14_400_000L)
                    put("updatedAtMillis", now - 14_400_000L)
                    putNull("completedAtMillis")
                    put("recurrence", "WEEKLY")
                    put("photoPaths", "")
                    put("workspace", "HOSPITAL")
                }
            )

            // Seed one follow-up note on ADM-101 so Task Detail immediately demonstrates timestamped log
            db.insert(
                "follow_up_notes",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("taskId", task1Id)
                    put(
                        "note",
                        "Bay 3 unit passed flow test; awaiting final pressure check on Bay 4 backup unit."
                    )
                    put("createdAtMillis", now - 3_600_000L)
                }
            )
        }
    }
}
