package com.aipos.aipospm.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.aipos.aipospm.security.CryptoManager

@Database(
    entities = [PasswordEntry::class, ApiKeyEntry::class, Category::class, PasskeyEntry::class],
    version = 9,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7)
    ]
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun passwordDao(): PasswordDao
    abstract fun apiKeyDao(): ApiKeyDao
    abstract fun categoryDao(): CategoryDao
    abstract fun passkeyDao(): PasskeyDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        internal val MIGRATION_7_8: Migration = createMigration7To8()

        /**
         * Room v8 -> v9 migration (#35):
         * - Adds optional `email`, `additionalUrlsJson`, `encryptedCustomFields`, and `customFieldsIv`
         *   columns to `passwords` (leaving existing `username` values untouched).
         * - Adds `encryptedCustomFields` and `customFieldsIv` columns to `api_keys`.
         */
        internal val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE passwords ADD COLUMN email TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE passwords ADD COLUMN additionalUrlsJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE passwords ADD COLUMN encryptedCustomFields TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE passwords ADD COLUMN customFieldsIv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE api_keys ADD COLUMN encryptedCustomFields TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE api_keys ADD COLUMN customFieldsIv TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Room v7 -> v8 migration: adds `encryptedNotes` + `notesIv` to `passwords` and `api_keys`,
         * encrypts every legacy non-empty plaintext `notes` cell with AES-256-GCM, and wipes the
         * plaintext `notes` column to `''`.
         */
        internal fun createMigration7To8(
            encryptor: (String) -> Pair<String, String> = { CryptoManager.shared.encrypt(it) }
        ): Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE passwords ADD COLUMN encryptedNotes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE passwords ADD COLUMN notesIv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE api_keys ADD COLUMN encryptedNotes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE api_keys ADD COLUMN notesIv TEXT NOT NULL DEFAULT ''")

                migratePlaintextNotesTable(db, "passwords", encryptor)
                migratePlaintextNotesTable(db, "api_keys", encryptor)
            }
        }

        internal fun migratePlaintextNotesTable(
            db: SupportSQLiteDatabase,
            tableName: String,
            encryptor: (String) -> Pair<String, String>
        ): Int {
            require(tableName == "passwords" || tableName == "api_keys") {
                "Unexpected table name for notes migration: $tableName"
            }
            val legacyRows = mutableListOf<Pair<Int, String>>()
            db.query("SELECT id, notes FROM $tableName WHERE notes != ''").use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getInt(0)
                    val plainNotes = cursor.getString(1) ?: ""
                    if (plainNotes.isNotEmpty()) {
                        legacyRows.add(id to plainNotes)
                    }
                }
            }
            for ((id, plainNotes) in legacyRows) {
                val (encNotes, notesIv) = encryptor(plainNotes)
                db.execSQL(
                    "UPDATE $tableName SET encryptedNotes = ?, notesIv = ?, notes = '' WHERE id = ?",
                    arrayOf<Any>(encNotes, notesIv, id)
                )
            }
            return legacyRows.size
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "aipos_password_manager.db"
                )
                    .addMigrations(MIGRATION_7_8, MIGRATION_8_9)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
