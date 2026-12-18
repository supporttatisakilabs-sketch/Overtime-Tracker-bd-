package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.ClearedMonth
import com.example.data.model.DeductionRecord
import com.example.data.model.FestivalBonusRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PersonalExpenseRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.TrashItem
import com.example.data.model.UserProfile
import com.example.data.repository.OvertimeRepository
import com.example.util.CloudSyncPolicy
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusEntry
import com.example.util.FestivalBonusStore
import com.example.util.FestivalBonusType
import com.example.util.RestoreMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseMigrationAndBackupTest {

    private fun openMigratedRoomDb(context: Context, dbName: String): AppDatabase {
        return Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
                AppDatabase.MIGRATION_10_11,
                AppDatabase.MIGRATION_11_12,
                AppDatabase.MIGRATION_12_13,
                AppDatabase.MIGRATION_13_14
            )
            .allowMainThreadQueries()
            .build()
    }

    private fun createRawSqliteDb(
        context: Context,
        dbName: String,
        version: Int,
        onCreateSql: (SQLiteDatabase) -> Unit
    ) {
        context.deleteDatabase(dbName)
        val helper = object : SQLiteOpenHelper(context, dbName, null, version) {
            override fun onCreate(db: SQLiteDatabase) {
                onCreateSql(db)
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        helper.writableDatabase.close()
    }

    @Test
    fun migrateFromVersion1To12_preservesLegacyRowsAndProfile(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v1_to_v12.db"
        createRawSqliteDb(context, dbName, 1) { db ->
            db.execSQL(
                """
                CREATE TABLE overtime_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    otHours REAL NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE user_profile (
                    id INTEGER PRIMARY KEY NOT NULL,
                    userName TEXT NOT NULL,
                    basicSalary REAL NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("INSERT INTO overtime_records (id, date, yearMonth, otHours) VALUES (7, '2025-05-10', '2025-05', 3.5)")
            db.execSQL("INSERT INTO user_profile (id, userName, basicSalary) VALUES (1, 'Karim Mia', 12500.0)")
        }

        val migrated = openMigratedRoomDb(context, dbName)
        try {
            val ot = migrated.overtimeDao().getRecordByDate("2025-05-10")
            assertNotNull(ot)
            assertEquals(7L, ot!!.id)
            assertEquals(3.5, ot.otHours, 0.001)
            assertEquals("REGULAR", ot.shiftType)

            val profile = migrated.userProfileDao().getUserProfileOnce()
            assertNotNull(profile)
            assertEquals("Karim Mia", profile!!.userName)
            assertEquals(12500.0, profile.basicSalary, 0.01)

            // Verify new v12 table is operational
            migrated.festivalBonusDao().insertOrUpdate(
                FestivalBonusRecord(yearMonth = "2025-06", percentage = 100, serviceMonths = 12)
            )
            assertEquals(1, migrated.festivalBonusDao().getAllBonusesOnce().size)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrateFromVersion2To12_preservesOtPieceAndProfile(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v2_to_v12.db"
        createRawSqliteDb(context, dbName, 2) { db ->
            db.execSQL(
                """
                CREATE TABLE overtime_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    otHours REAL NOT NULL,
                    hasNightBill INTEGER NOT NULL,
                    hasTiffinBill INTEGER NOT NULL,
                    isHoliday INTEGER NOT NULL,
                    shiftType TEXT NOT NULL,
                    note TEXT NOT NULL,
                    hourlyRateSnapshot REAL NOT NULL,
                    calculatedAmount REAL NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE piece_rate_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    itemName TEXT NOT NULL,
                    pieceCount INTEGER NOT NULL,
                    ratePerPiece REAL NOT NULL,
                    totalAmount REAL NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE user_profile (
                    id INTEGER PRIMARY KEY NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    language TEXT NOT NULL,
                    lastCloudSyncTime INTEGER NOT NULL,
                    cloudSyncStatus TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO overtime_records VALUES
                (11, '2026-01-14', '2026-01', 4.0, 1, 1, 0, 'NIGHT', 'Urgent shipment', 95.0, 380.0, 1700000000000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO piece_rate_records VALUES
                (22, '2026-01-15', '2026-01', 'Sleeve Hem', 120, 3.0, 360.0, 'Line A', 1700000001000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO user_profile VALUES
                (1, 'Rahima Khatun', 'Green Knit', 'Operator', 'EMP-102', 'Grade 4', 0, 9880.0, 4940.0, 750.0, 450.0, 1250.0, 1000.0, 150.0, 50.0, 0.0, 60.0, 'bn', 1700000002000, 'Synced')
                """.trimIndent()
            )
        }

        val migrated = openMigratedRoomDb(context, dbName)
        try {
            val ot = migrated.overtimeDao().getRecordByDate("2026-01-14")!!
            assertEquals(4.0, ot.otHours, 0.001)
            assertTrue(ot.hasNightBill)
            assertEquals(380.0, ot.calculatedAmount, 0.01)

            val pr = migrated.pieceRateDao().getPieceRecordById(22L)!!
            assertEquals("Sleeve Hem", pr.itemName)
            assertEquals(360.0, pr.totalAmount, 0.01)

            val prof = migrated.userProfileDao().getUserProfileOnce()!!
            assertEquals("Rahima Khatun", prof.userName)
            assertEquals(9880.0, prof.basicSalary, 0.01)
            assertEquals(1, prof.maxAbsentForBonus)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrateFromVersion11To12_preservesAllSixTablesLosslessly(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v11_to_v12.db"
        createRawSqliteDb(context, dbName, 11) { db ->
            db.execSQL(
                """
                CREATE TABLE overtime_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    otHours REAL NOT NULL,
                    hasNightBill INTEGER NOT NULL,
                    hasTiffinBill INTEGER NOT NULL,
                    isHoliday INTEGER NOT NULL,
                    shiftType TEXT NOT NULL,
                    note TEXT NOT NULL,
                    hourlyRateSnapshot REAL NOT NULL,
                    calculatedAmount REAL NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE piece_rate_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    itemName TEXT NOT NULL,
                    pieceCount INTEGER NOT NULL,
                    ratePerPiece REAL NOT NULL,
                    totalAmount REAL NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE user_profile (
                    id INTEGER NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    maxAbsentForBonus INTEGER NOT NULL,
                    maxLeaveForBonus INTEGER,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    language TEXT NOT NULL,
                    hasAcceptedPrivacyPolicy INTEGER NOT NULL,
                    privacyPolicyAcceptedAt INTEGER NOT NULL,
                    lastCloudSyncTime INTEGER NOT NULL,
                    cloudSyncStatus TEXT NOT NULL,
                    PRIMARY KEY(id)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE monthly_salary_settings (
                    yearMonth TEXT NOT NULL PRIMARY KEY,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    grossSalary REAL NOT NULL,
                    hourlyOtRate REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    maxAbsentForBonus INTEGER NOT NULL,
                    maxLeaveForBonus INTEGER,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    isLocked INTEGER NOT NULL,
                    lockedAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE trash_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    itemType TEXT NOT NULL,
                    originalId INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    subtitle TEXT NOT NULL,
                    date TEXT NOT NULL,
                    jsonData TEXT NOT NULL,
                    deletedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE deduction_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    type TEXT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    amount REAL NOT NULL,
                    description TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )

            db.execSQL("INSERT INTO overtime_records VALUES (101, '2026-10-05', '2026-10', 2.5, 0, 1, 0, 'REGULAR', 'Sample OT', 100.0, 250.0, 1760000000000)")
            db.execSQL("INSERT INTO piece_rate_records VALUES (201, '2026-10-06', '2026-10', 'Collar Stitch', 80, 4.0, 320.0, 'Batch 2', 1760000001000)")
            db.execSQL("INSERT INTO user_profile VALUES (1, 'Tariqul Islam', 'BD Apparels', 'Sr. Operator', 'W-909', 'G-3', 0, 10400.0, 5200.0, 750.0, 450.0, 1250.0, 1200.0, 1, 2, 200.0, 60.0, 0.0, 50.0, 'bn', 1, 1760000002000, 1760000003000, 'Synced')")
            db.execSQL("INSERT INTO monthly_salary_settings VALUES ('2026-10', 10400.0, 5200.0, 750.0, 450.0, 1250.0, 18050.0, 100.0, 1200.0, 1, 2, 200.0, 60.0, 0, 'Tariqul Islam', 'BD Apparels', 'Sr. Operator', 'W-909', 'G-3', 0.0, 50.0, 1, 1760000004000, 1760000005000)")
            db.execSQL("INSERT INTO trash_items VALUES (301, 'OT', 99, 'OT 2.0h', '2026-10-01', '2026-10-01', '{}', 1760000006000)")
            db.execSQL("INSERT INTO deduction_records VALUES (401, 'ADVANCE', '2026-10-12', '2026-10', 1500.0, 'Emergency advance', 1760000007000)")
        }

        val migrated = openMigratedRoomDb(context, dbName)
        try {
            val otList = migrated.overtimeDao().getRecordsByMonthOnce("2026-10")
            assertEquals(1, otList.size)
            assertEquals(101L, otList[0].id)
            assertEquals(250.0, otList[0].calculatedAmount, 0.01)

            val piece = migrated.pieceRateDao().getPieceRecordById(201L)!!
            assertEquals("Collar Stitch", piece.itemName)
            assertEquals(320.0, piece.totalAmount, 0.01)

            val profile = migrated.userProfileDao().getUserProfileOnce()!!
            assertEquals("Tariqul Islam", profile.userName)
            assertEquals(10400.0, profile.basicSalary, 0.01)
            assertTrue(profile.hasAcceptedPrivacyPolicy)

            val monthSettings = migrated.monthlySalaryDao().getSettingsForMonthOnce("2026-10")!!
            assertTrue(monthSettings.isLocked)
            assertEquals(18050.0, monthSettings.grossSalary, 0.01)

            val trashList = migrated.trashDao().getAllTrashItemsOnce()
            assertEquals(1, trashList.size)
            assertEquals(301L, trashList[0].id)

            val ded = migrated.deductionDao().getDeductionById(401L)!!
            assertEquals("ADVANCE", ded.type)
            assertEquals(1500.0, ded.amount, 0.01)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun nonDestructiveFallbackGuard_rejectsDowngradeWithoutDroppingUserData(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_downgrade_guard.db"
        createRawSqliteDb(context, dbName, 99) { db ->
            db.execSQL("CREATE TABLE user_profile (id INTEGER PRIMARY KEY NOT NULL, userName TEXT NOT NULL)")
            db.execSQL("INSERT INTO user_profile VALUES (1, 'Protected User')")
        }

        val db = openMigratedRoomDb(context, dbName)
        var threwMigrationFailure = false
        try {
            db.userProfileDao().getUserProfileOnce()
        } catch (_: IllegalStateException) {
            threwMigrationFailure = true
        } finally {
            db.close()
        }
        assertTrue("Destructive migration must remain disabled (throws instead of wiping data)", threwMigrationFailure)

        // Verify original SQLite file still retains user row intact
        val raw = SQLiteDatabase.openDatabase(
            context.getDatabasePath(dbName).absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        raw.use { sqlite ->
            sqlite.rawQuery("SELECT userName FROM user_profile WHERE id = 1", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Protected User", cursor.getString(0))
            }
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun legacyFestivalBonusStore_backfillsLosslesslyIntoRoomV12_withoutOverwritingExistingRoomRow(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("overtime_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
        FestivalBonusStore.clearAll(context)

        // Seed 2 legacy entries in SharedPreferences
        FestivalBonusStore.saveForMonth(
            context,
            FestivalBonusEntry(
                yearMonth = "2026-03",
                isEnabled = true,
                bonusType = FestivalBonusType.EID_UL_FITR,
                baseType = FestivalBonusBaseType.BASIC,
                percentage = 100,
                serviceMonths = 12,
                note = "Legacy Fitr"
            )
        )
        FestivalBonusStore.saveForMonth(
            context,
            FestivalBonusEntry(
                yearMonth = "2026-06",
                isEnabled = true,
                bonusType = FestivalBonusType.EID_UL_ADHA,
                baseType = FestivalBonusBaseType.GROSS,
                percentage = 50,
                serviceMonths = 6,
                note = "Legacy Adha"
            )
        )

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            // Pre-seed a newer Room record for 2026-06 to prove INSERT OR IGNORE preserves Room precedence
            db.festivalBonusDao().insertOrUpdate(
                FestivalBonusRecord(
                    yearMonth = "2026-06",
                    bonusType = FestivalBonusType.EID_UL_ADHA.code,
                    baseType = FestivalBonusBaseType.CUSTOM.code,
                    customAmount = 9500.0,
                    note = "Room Priority"
                )
            )

            val repo = OvertimeRepository(db, context)
            repo.backfillLegacyFestivalBonusesIfNeeded()

            val fitr = repo.getFestivalBonusForMonthOnce("2026-03")
            assertNotNull(fitr)
            assertEquals("Legacy Fitr", fitr!!.note)
            assertEquals(100, fitr.percentage)

            val adha = repo.getFestivalBonusForMonthOnce("2026-06")!!
            assertEquals("Room Priority", adha.note)
            assertEquals(9500.0, adha.customAmount, 0.01)

            // Migrated entry queued for Cloud Sync
            assertTrue(repo.getPendingFestivalBonusSyncYms().contains("2026-03"))
        } finally {
            db.close()
        }
    }

    @Test
    fun festivalBonusCrud_trashJson_andCloudSyncPolicyParity(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("overtime_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OvertimeRepository(db, context)
            val entry = FestivalBonusEntry(
                yearMonth = "2026-04",
                isEnabled = true,
                bonusType = FestivalBonusType.OTHER_FESTIVAL,
                baseType = FestivalBonusBaseType.CUSTOM,
                percentage = 100,
                serviceMonths = 12,
                customAmount = 7500.0,
                note = "Pohela Boishakh"
            )
            repo.saveFestivalBonus(entry, autoSync = false)
            val stored = repo.getFestivalBonusForMonthOnce("2026-04")!!
            assertEquals(1, repo.getAllFestivalBonuses().first().size)
            assertTrue(repo.getPendingFestivalBonusSyncYms().contains("2026-04"))
            assertFalse(repo.getDeletedFestivalBonusYms().contains("2026-04"))

            // Firestore map round-trip parity
            val mapped = repo.festivalBonusToMap(stored)
            val restored = repo.mapToFestivalBonus(mapped)!!
            assertEquals(stored, restored)

            // Delete creates tombstone & clears pending queue
            repo.deleteFestivalBonus("2026-04", autoSync = false)
            assertNull(repo.getFestivalBonusForMonthOnce("2026-04"))
            assertTrue(repo.getDeletedFestivalBonusYms().contains("2026-04"))
            assertFalse(repo.getPendingFestivalBonusSyncYms().contains("2026-04"))

            // TrashItem JSON round-trip parity
            val ot = OvertimeRecord(
                id = 55L,
                date = "2026-08-19",
                yearMonth = "2026-08",
                otHours = 3.0,
                hasNightBill = true,
                shiftType = "NIGHT",
                note = "Night Shift",
                hourlyRateSnapshot = 110.0,
                calculatedAmount = 330.0
            )
            val otBack = TrashItem.fromOvertimeRecord(ot).toOvertimeRecord()!!
            assertEquals(ot.date, otBack.date)
            assertEquals(ot.calculatedAmount, otBack.calculatedAmount, 0.01)

            val pr = PieceRateRecord(
                id = 66L,
                date = "2026-08-20",
                yearMonth = "2026-08",
                itemName = "Button",
                pieceCount = 200,
                ratePerPiece = 1.5,
                totalAmount = 300.0
            )
            val prBack = TrashItem.fromPieceRateRecord(pr).toPieceRateRecord()!!
            assertEquals(pr.itemName, prBack.itemName)
            assertEquals(pr.totalAmount, prBack.totalAmount, 0.01)

            // CloudSyncPolicy delta watermark for festivalBonusSince
            val deltaPlan = CloudSyncPolicy.evaluateCollectionRestorePlan(
                forceFullSync = false,
                hasCompletedInitialRestore = true,
                cloudSyncTime = 200_000L,
                lastKnownCloudSyncTime = 100_000L,
                otWatermark = 100_000L,
                pieceWatermark = 100_000L,
                monthlyWatermark = 100_000L,
                deductionWatermark = 100_000L,
                trashWatermark = 100_000L,
                festivalBonusWatermark = 150_000L
            )
            assertEquals(RestoreMode.DELTA, deltaPlan.restoreMode)
            assertEquals(90_000L, deltaPlan.festivalBonusSince)

            assertTrue(repo.awaitPendingCloudWrites(timeoutMs = 5_000L))
        } finally {
            db.close()
        }
    }

    @Test
    fun migrateFromVersion12To13_preservesAllExistingDataAndAddsPersonalExpenses(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v12_to_v13.db"
        createRawSqliteDb(context, dbName, 12) { db ->
            db.execSQL(
                """
                CREATE TABLE overtime_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    otHours REAL NOT NULL,
                    hasNightBill INTEGER NOT NULL,
                    hasTiffinBill INTEGER NOT NULL,
                    isHoliday INTEGER NOT NULL,
                    shiftType TEXT NOT NULL,
                    note TEXT NOT NULL,
                    hourlyRateSnapshot REAL NOT NULL,
                    calculatedAmount REAL NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE user_profile (
                    id INTEGER NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    maxAbsentForBonus INTEGER NOT NULL,
                    maxLeaveForBonus INTEGER,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    language TEXT NOT NULL,
                    hasAcceptedPrivacyPolicy INTEGER NOT NULL,
                    privacyPolicyAcceptedAt INTEGER NOT NULL,
                    lastCloudSyncTime INTEGER NOT NULL,
                    cloudSyncStatus TEXT NOT NULL,
                    PRIMARY KEY(id)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE piece_rate_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    itemName TEXT NOT NULL,
                    pieceCount INTEGER NOT NULL,
                    ratePerPiece REAL NOT NULL,
                    totalAmount REAL NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE monthly_salary_settings (
                    yearMonth TEXT NOT NULL PRIMARY KEY,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    grossSalary REAL NOT NULL,
                    hourlyOtRate REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    maxAbsentForBonus INTEGER NOT NULL,
                    maxLeaveForBonus INTEGER,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    isLocked INTEGER NOT NULL,
                    lockedAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE trash_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    itemType TEXT NOT NULL,
                    originalId INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    subtitle TEXT NOT NULL,
                    date TEXT NOT NULL,
                    jsonData TEXT NOT NULL,
                    deletedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE deduction_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    type TEXT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    amount REAL NOT NULL,
                    description TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE festival_bonus_records (
                    yearMonth TEXT NOT NULL PRIMARY KEY,
                    isEnabled INTEGER NOT NULL,
                    bonusType TEXT NOT NULL,
                    baseType TEXT NOT NULL,
                    percentage INTEGER NOT NULL,
                    serviceMonths INTEGER NOT NULL,
                    customAmount REAL NOT NULL,
                    note TEXT NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )

            db.execSQL("INSERT INTO overtime_records VALUES (10, '2026-11-15', '2026-11', 0.0, 0, 0, 0, 'LEAVE', 'Legacy leave', 90.0, 0.0, 1760000000000)")
            db.execSQL("INSERT INTO user_profile VALUES (1, 'Mina Begum', 'Apex Knit', 'Helper', 'EMP-12', 'G-4', 0, 8390.0, 4195.0, 750.0, 450.0, 1250.0, 1000.0, 0, -1, 150.0, 50.0, 0.0, 40.0, 'bn', 1, 1760000001000, 1760000002000, 'Synced')")
            db.execSQL("INSERT INTO deduction_records VALUES (77, 'ADVANCE', '2026-11-10', '2026-11', 1000.0, 'Factory advance', 1760000003000)")
        }

        val migrated = openMigratedRoomDb(context, dbName)
        try {
            val ot = migrated.overtimeDao().getRecordByDate("2026-11-15")!!
            assertEquals(10L, ot.id)
            assertEquals("LEAVE", ot.shiftType)
            assertEquals("", ot.leaveCategory)

            val prof = migrated.userProfileDao().getUserProfileOnce()!!
            assertEquals("Mina Begum", prof.userName)
            assertEquals(0, prof.customPayDayOfMonth)

            val ded = migrated.deductionDao().getDeductionById(77L)!!
            assertEquals(1000.0, ded.amount, 0.01)

            val newId = migrated.personalExpenseDao().insertOrUpdate(
                PersonalExpenseRecord(
                    category = "HOME_REMITTANCE",
                    date = "2026-11-18",
                    yearMonth = "2026-11",
                    amount = 4500.0,
                    note = "Sent home"
                )
            )
            val savedExp = migrated.personalExpenseDao().getExpenseById(newId)!!
            assertEquals("HOME_REMITTANCE", savedExp.category)
            assertEquals(4500.0, savedExp.amount, 0.01)
            // Confirm deductions table was completely untouched
            assertEquals(1, migrated.deductionDao().getAllDeductions().size)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrateFromVersion13To14_preservesAllEightTablesAndAddsClearedMonths(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v13_to_v14.db"
        createRawSqliteDb(context, dbName, 13) { db ->
            db.execSQL(
                """
                CREATE TABLE overtime_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    otHours REAL NOT NULL,
                    hasNightBill INTEGER NOT NULL,
                    hasTiffinBill INTEGER NOT NULL,
                    isHoliday INTEGER NOT NULL,
                    shiftType TEXT NOT NULL,
                    leaveCategory TEXT NOT NULL,
                    note TEXT NOT NULL,
                    hourlyRateSnapshot REAL NOT NULL,
                    calculatedAmount REAL NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE user_profile (
                    id INTEGER NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    maxAbsentForBonus INTEGER NOT NULL,
                    maxLeaveForBonus INTEGER,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    language TEXT NOT NULL,
                    hasAcceptedPrivacyPolicy INTEGER NOT NULL,
                    privacyPolicyAcceptedAt INTEGER NOT NULL,
                    lastCloudSyncTime INTEGER NOT NULL,
                    cloudSyncStatus TEXT NOT NULL,
                    customPayDayOfMonth INTEGER NOT NULL,
                    PRIMARY KEY(id)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE piece_rate_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    itemName TEXT NOT NULL,
                    pieceCount INTEGER NOT NULL,
                    ratePerPiece REAL NOT NULL,
                    totalAmount REAL NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE monthly_salary_settings (
                    yearMonth TEXT NOT NULL PRIMARY KEY,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    grossSalary REAL NOT NULL,
                    hourlyOtRate REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    maxAbsentForBonus INTEGER NOT NULL,
                    maxLeaveForBonus INTEGER,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    isLocked INTEGER NOT NULL,
                    lockedAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE trash_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    itemType TEXT NOT NULL,
                    originalId INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    subtitle TEXT NOT NULL,
                    date TEXT NOT NULL,
                    jsonData TEXT NOT NULL,
                    deletedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE deduction_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    type TEXT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    amount REAL NOT NULL,
                    description TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE festival_bonus_records (
                    yearMonth TEXT NOT NULL PRIMARY KEY,
                    isEnabled INTEGER NOT NULL,
                    bonusType TEXT NOT NULL,
                    baseType TEXT NOT NULL,
                    percentage INTEGER NOT NULL,
                    serviceMonths INTEGER NOT NULL,
                    customAmount REAL NOT NULL,
                    note TEXT NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE personal_expenses (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    category TEXT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    amount REAL NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_expenses_yearMonth` ON `personal_expenses` (`yearMonth`)")

            // Seed two months of data across all 8 tables
            db.execSQL("INSERT INTO user_profile VALUES (1, 'Nadia Akter', 'Desh Garments', 'Operator', 'ID-55', 'G-4', 0, 10000.0, 5000.0, 750.0, 450.0, 1250.0, 1000.0, 1, 2, 180.0, 55.0, 0.0, 45.0, 'bn', 1, 1760000000000, 1760000000000, 'Synced', 7)")
            db.execSQL("INSERT INTO overtime_records VALUES (1, '2026-08-10', '2026-08', 2.0, 0, 1, 0, 'REGULAR', '', 'Aug OT', 96.0, 192.0, 1760000001000)")
            db.execSQL("INSERT INTO overtime_records VALUES (2, '2026-09-10', '2026-09', 3.0, 1, 0, 0, 'NIGHT', '', 'Sep OT', 96.0, 288.0, 1760000002000)")
            db.execSQL("INSERT INTO piece_rate_records VALUES (10, '2026-08-12', '2026-08', 'Pocket', 100, 2.0, 200.0, '', 1760000003000)")
            db.execSQL("INSERT INTO piece_rate_records VALUES (11, '2026-09-12', '2026-09', 'Cuff', 150, 2.0, 300.0, '', 1760000004000)")
            db.execSQL("INSERT INTO monthly_salary_settings VALUES ('2026-08', 10000.0, 5000.0, 750.0, 450.0, 1250.0, 17450.0, 96.15, 1000.0, 1, 2, 180.0, 55.0, 0, 'Nadia Akter', 'Desh Garments', 'Operator', 'ID-55', 'G-4', 0.0, 45.0, 1, 1760000005000, 1760000005000)")
            db.execSQL("INSERT INTO monthly_salary_settings VALUES ('2026-09', 10000.0, 5000.0, 750.0, 450.0, 1250.0, 17450.0, 96.15, 1000.0, 1, 2, 180.0, 55.0, 0, 'Nadia Akter', 'Desh Garments', 'Operator', 'ID-55', 'G-4', 0.0, 45.0, 0, 0, 1760000006000)")
            db.execSQL("INSERT INTO deduction_records VALUES (20, 'ADVANCE', '2026-08-14', '2026-08', 500.0, 'Aug adv', 1760000007000)")
            db.execSQL("INSERT INTO deduction_records VALUES (21, 'PENALTY', '2026-09-14', '2026-09', 200.0, 'Sep pen', 1760000008000)")
            db.execSQL("INSERT INTO festival_bonus_records VALUES ('2026-08', 1, 'EID_UL_FITR', 'BASIC', 100, 12, 0.0, 'Aug Eid', 1760000009000)")
            db.execSQL("INSERT INTO festival_bonus_records VALUES ('2026-09', 1, 'EID_UL_ADHA', 'BASIC', 100, 12, 0.0, 'Sep Eid', 1760000010000)")
            db.execSQL("INSERT INTO personal_expenses VALUES (30, 'FOOD', '2026-08-15', '2026-08', 800.0, 'Lunch', 1760000011000, 1760000011000)")
            db.execSQL("INSERT INTO personal_expenses VALUES (31, 'RENT', '2026-09-15', '2026-09', 3000.0, 'Room', 1760000012000, 1760000012000)")
            db.execSQL("INSERT INTO trash_items VALUES (40, 'OT', 99, 'Deleted OT', '2026-08-05', '2026-08-05', '{\"yearMonth\":\"2026-08\"}', 1760000013000)")
        }

        val migrated = openMigratedRoomDb(context, dbName)
        try {
            // Verify all existing rows survived migration
            assertEquals("Nadia Akter", migrated.userProfileDao().getUserProfileOnce()!!.userName)
            assertEquals(2, migrated.overtimeDao().getAllRecordsList().size)
            assertEquals(2, migrated.pieceRateDao().getAllPieceRecordsList().size)
            assertEquals(2, migrated.monthlySalaryDao().getAllSettings().size)
            assertEquals(2, migrated.deductionDao().getAllDeductions().size)
            assertEquals(2, migrated.festivalBonusDao().getAllBonusesOnce().size)
            assertEquals(2, migrated.personalExpenseDao().getAllExpenses().size)
            assertEquals(1, migrated.trashDao().getAllTrashItemsOnce().size)

            // Verify cleared_months CRUD and single-month delete isolation
            migrated.clearedMonthDao().insertOrUpdate(ClearedMonth("2026-08", 1760000020000L))
            assertTrue(migrated.clearedMonthDao().isMonthCleared("2026-08"))
            assertFalse(migrated.clearedMonthDao().isMonthCleared("2026-09"))

            migrated.overtimeDao().deleteByYearMonth("2026-08")
            migrated.pieceRateDao().deleteByYearMonth("2026-08")
            migrated.monthlySalaryDao().deleteByYearMonth("2026-08")
            migrated.deductionDao().deleteByYearMonth("2026-08")
            migrated.festivalBonusDao().deleteByYearMonth("2026-08")
            migrated.personalExpenseDao().deleteByYearMonth("2026-08")

            // 2026-08 cleared cleanly while 2026-09 and UserProfile remain 100% intact
            assertTrue(migrated.overtimeDao().getRecordsByMonthOnce("2026-08").isEmpty())
            assertEquals(1, migrated.overtimeDao().getRecordsByMonthOnce("2026-09").size)
            assertTrue(migrated.pieceRateDao().getPieceRecordsByMonthOnce("2026-08").isEmpty())
            assertEquals(1, migrated.pieceRateDao().getPieceRecordsByMonthOnce("2026-09").size)
            assertNull(migrated.monthlySalaryDao().getSettingsForMonthOnce("2026-08"))
            assertNotNull(migrated.monthlySalaryDao().getSettingsForMonthOnce("2026-09"))
            assertTrue(migrated.deductionDao().getDeductionsForMonthOnce("2026-08").isEmpty())
            assertEquals(1, migrated.deductionDao().getDeductionsForMonthOnce("2026-09").size)
            assertNull(migrated.festivalBonusDao().getBonusForMonthOnce("2026-08"))
            assertNotNull(migrated.festivalBonusDao().getBonusForMonthOnce("2026-09"))
            assertTrue(migrated.personalExpenseDao().getExpensesForMonthOnce("2026-08").isEmpty())
            assertEquals(1, migrated.personalExpenseDao().getExpensesForMonthOnce("2026-09").size)
            assertEquals("Nadia Akter", migrated.userProfileDao().getUserProfileOnce()!!.userName)

            migrated.clearedMonthDao().deleteByYearMonth("2026-08")
            assertFalse(migrated.clearedMonthDao().isMonthCleared("2026-08"))
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun clearMonthData_andRestoreMonthFromProfile_isolatesOtherMonthsAndBlocksAutoSnapshot(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("overtime_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
        FestivalBonusStore.clearAll(context)

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OvertimeRepository(db, context)
            val profile = UserProfile(
                userName = "Rasheda Begum",
                companyName = "Sonali Knitwear",
                basicSalary = 12000.0,
                houseRent = 6000.0,
                medicalAllowance = 750.0,
                conveyanceAllowance = 450.0,
                foodAllowance = 1250.0,
                attendanceBonus = 1000.0
            )
            repo.saveProfile(profile, autoSync = false)

            // Seed 2026-08 and 2026-09 across every data type
            repo.saveMonthlySalarySettings(
                MonthlySalarySettings(yearMonth = "2026-08", basicSalary = 10000.0, userName = "Rasheda Begum", isLocked = true),
                autoSync = false
            )
            repo.saveMonthlySalarySettings(
                MonthlySalarySettings(yearMonth = "2026-09", basicSalary = 11000.0, userName = "Rasheda Begum"),
                autoSync = false
            )
            repo.insertOrUpdateOvertime(
                OvertimeRecord(id = 1001L, date = "2026-08-05", yearMonth = "2026-08", otHours = 3.0, hourlyRateSnapshot = 100.0, calculatedAmount = 300.0),
                autoSync = false
            )
            repo.insertOrUpdateOvertime(
                OvertimeRecord(id = 1002L, date = "2026-09-05", yearMonth = "2026-09", otHours = 2.0, hourlyRateSnapshot = 110.0, calculatedAmount = 220.0),
                autoSync = false
            )
            val augPieceId = repo.insertPieceRate(
                PieceRateRecord(id = 2001L, date = "2026-08-06", yearMonth = "2026-08", itemName = "Collar", pieceCount = 50, ratePerPiece = 4.0, totalAmount = 200.0),
                autoSync = false
            )
            val sepPieceId = repo.insertPieceRate(
                PieceRateRecord(id = 2002L, date = "2026-09-06", yearMonth = "2026-09", itemName = "Sleeve", pieceCount = 60, ratePerPiece = 4.0, totalAmount = 240.0),
                autoSync = false
            )
            val augDedId = repo.saveDeduction(
                DeductionRecord(id = 3001L, type = "ADVANCE", date = "2026-08-07", yearMonth = "2026-08", amount = 500.0),
                autoSync = false
            )
            repo.saveDeduction(
                DeductionRecord(id = 3002L, type = "ADVANCE", date = "2026-09-07", yearMonth = "2026-09", amount = 300.0),
                autoSync = false
            )
            val augExpId = repo.savePersonalExpense(
                PersonalExpenseRecord(id = 4001L, category = "FOOD_MESS", date = "2026-08-08", yearMonth = "2026-08", amount = 700.0),
                autoSync = false
            )
            repo.savePersonalExpense(
                PersonalExpenseRecord(id = 4002L, category = "HOUSE_RENT", date = "2026-09-08", yearMonth = "2026-09", amount = 3500.0),
                autoSync = false
            )
            repo.saveFestivalBonus(FestivalBonusEntry(yearMonth = "2026-08", customAmount = 4000.0), autoSync = false)
            repo.saveFestivalBonus(FestivalBonusEntry(yearMonth = "2026-09", customAmount = 4500.0), autoSync = false)

            val augTrashId = db.trashDao().insertTrashItem(
                TrashItem(id = 5001L, itemType = "OT", originalId = 99L, title = "Aug Trash", subtitle = "", date = "2026-08-01", jsonData = """{"yearMonth":"2026-08"}""")
            )
            db.trashDao().insertTrashItem(
                TrashItem(id = 5002L, itemType = "OT", originalId = 98L, title = "Sep Trash", subtitle = "", date = "2026-09-01", jsonData = """{"yearMonth":"2026-09"}""")
            )

            // Verify pre-clear impact preview counts
            val preview = repo.getMonthDataCounts("2026-08")
            assertEquals(1, preview.otCount)
            assertEquals(1, preview.pieceCount)
            assertEquals(1, preview.deductionCount)
            assertEquals(1, preview.personalExpenseCount)
            assertEquals(1, preview.trashCount)
            assertTrue(preview.hasMonthlySnapshot)
            assertTrue(preview.hasFestivalBonus)
            assertFalse(preview.isCleared)

            // Clear locked 2026-08 completely
            assertTrue(repo.clearMonthData("2026-08", autoSync = false))
            assertTrue(repo.isMonthClearedOnce("2026-08"))
            assertFalse(repo.isMonthClearedOnce("2026-09"))

            // 2026-08 records are completely gone locally
            assertTrue(repo.getOvertimeRecordsOnce("2026-08").isEmpty())
            assertTrue(db.pieceRateDao().getPieceRecordsByMonthOnce("2026-08").isEmpty())
            assertNull(repo.getMonthlySalarySettingsOnce("2026-08"))
            assertTrue(db.deductionDao().getDeductionsForMonthOnce("2026-08").isEmpty())
            assertTrue(db.personalExpenseDao().getExpensesForMonthOnce("2026-08").isEmpty())
            assertNull(repo.getFestivalBonusForMonthOnce("2026-08"))
            assertFalse(db.trashDao().getAllTrashItemsOnce().any { it.matchesYearMonth("2026-08") })

            // Cloud tombstones & cleared marker queued, pending uploads removed for 2026-08
            assertTrue(repo.getDeletedOtDates().contains("2026-08-05"))
            assertTrue(repo.getDeletedPieceIds().contains(augPieceId.toString()))
            assertTrue(repo.getDeletedDeductionIds().contains(augDedId.toString()))
            assertTrue(repo.getDeletedPersonalExpenseIds().contains(augExpId.toString()))
            assertTrue(repo.getDeletedTrashIds().contains(augTrashId.toString()))
            assertTrue(repo.getDeletedMonthlySalaryYms().contains("2026-08"))
            assertTrue(repo.getDeletedFestivalBonusYms().contains("2026-08"))
            assertTrue(repo.getPendingClearedMonthYms().contains("2026-08"))
            assertFalse(repo.getPendingMonthlySyncYms().contains("2026-08"))

            // Profile & 2026-09 remain 100% untouched
            assertEquals(12000.0, repo.getProfileOnce().basicSalary, 0.01)
            assertEquals(1, repo.getOvertimeRecordsOnce("2026-09").size)
            assertNotNull(repo.getPieceRateById(sepPieceId))
            assertNotNull(repo.getMonthlySalarySettingsOnce("2026-09"))
            assertNotNull(repo.getFestivalBonusForMonthOnce("2026-09"))
            assertEquals(1, db.trashDao().getAllTrashItemsOnce().size)

            // Snapshot auto-creation guards MUST prevent recreating 2026-08
            assertNull(repo.ensureMonthSnapshotExists("2026-08", profile, "2026-10"))
            assertNull(repo.freezeMonthSnapshotIfMissing("2026-08", profile, isLocked = true, autoSync = false))
            repo.autoFinalizePastMonthSnapshots("2026-10", autoSync = false)
            assertNull(repo.getMonthlySalarySettingsOnce("2026-08"))

            // ClearedMonth map round-trip
            val cm = ClearedMonth("2026-08", 1760000099000L)
            val mapped = repo.clearedMonthToMap(cm)
            val unmapped = repo.mapToClearedMonth(mapped)
            assertEquals(cm, unmapped)

            // Explicitly restore 2026-08 from Profile
            val restoredSnapshot = repo.restoreMonthFromProfile("2026-08", currentCalendarYm = "2026-10", autoSync = false)
            assertNotNull(restoredSnapshot)
            assertFalse(repo.isMonthClearedOnce("2026-08"))
            assertEquals(12000.0, restoredSnapshot!!.basicSalary, 0.01)
            assertTrue(repo.getDeletedClearedMonthYms().contains("2026-08"))
            assertFalse(repo.getPendingClearedMonthYms().contains("2026-08"))
            assertTrue(repo.getPendingMonthlySyncYms().contains("2026-08"))

            // Clearing and restoring on an empty profile un-clears and signals needsProfileSetup = true
            repo.saveProfile(UserProfile(), autoSync = false)
            assertTrue(repo.clearMonthData("2026-08", autoSync = false))
            assertTrue(repo.isMonthClearedOnce("2026-08"))
            val emptyOutcome = repo.restoreMonthFromProfileWithOutcome(
                yearMonth = "2026-08",
                currentCalendarYm = "2026-10",
                autoSync = false
            )
            assertTrue(emptyOutcome.unCleared)
            assertTrue(emptyOutcome.needsProfileSetup)
            assertNull(emptyOutcome.snapshot)
            assertFalse(repo.isMonthClearedOnce("2026-08"))
            assertTrue(repo.getDeletedClearedMonthYms().contains("2026-08"))
        } finally {
            db.close()
        }
    }
}
