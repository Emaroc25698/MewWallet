package com.mewwallet.app.backup

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mewwallet.app.data.database.MewDatabase
import com.mewwallet.app.domain.usecase.CategoryCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copies whole tables, so a new column can never be forgotten in the backup. */
class BackupManager(private val db: MewDatabase) {

    suspend fun create(password: CharArray): ByteArray = withContext(Dispatchers.IO) {
        val payload = db.withTransaction {
            val s = db.openHelper.writableDatabase
            BackupPayload(MewDatabase.VERSION, System.currentTimeMillis(), MewDatabase.TABLES.map { dump(s, it) })
        }
        BackupCodec.encrypt(payload, password)
    }

    /** Checks everything first and replaces data in one transaction: any problem rolls back to the old data. */
    suspend fun restore(file: ByteArray, password: CharArray) = withContext(Dispatchers.IO) {
        val p = BackupCodec.decrypt(file, password)
        if (p.schemaVersion != MewDatabase.VERSION) throw FileProblem("ไฟล์สำรองมาจากแอปคนละเวอร์ชัน (${p.schemaVersion}) ข้อมูลเดิมยังอยู่ครบ", "This backup is from another app version (${p.schemaVersion}). Your data is untouched.")
        if (p.tables.map { it.name }.toSet() != MewDatabase.TABLES.toSet()) throw incomplete()
        try {
            db.withTransaction {
                val s = db.openHelper.writableDatabase
                for (t in p.tables) if (t.columns.toSet() != columns(s, t.name).toSet()) throw incomplete()
                MewDatabase.TABLES.reversed().forEach { s.execSQL("DELETE FROM `$it`") }
                val byName = p.tables.associateBy { it.name }
                for (name in MewDatabase.TABLES) {
                    val t = byName.getValue(name)
                    for (row in t.rows) {
                        val v = ContentValues()
                        t.columns.forEachIndexed { i, c -> when (val x = row[i]) { null -> v.putNull("`$c`"); is Long -> v.put("`$c`", x); else -> v.put("`$c`", x as String) } }
                        s.insert(name, SQLiteDatabase.CONFLICT_ABORT, v)
                    }
                }
                s.query("PRAGMA foreign_key_check").use { if (it.moveToFirst()) throw incomplete() }
                // Pictures are not part of a backup, so links to them would be dead on a new phone.
                s.execSQL("UPDATE transactions SET imageFile = NULL"); s.execSQL("UPDATE savings_goals SET imageFile = NULL"); s.execSQL("DELETE FROM app_settings WHERE `key` = 'profile_image'")
            }
        } catch (e: android.database.SQLException) { throw incomplete() }
        db.book().seedCategories(CategoryCatalog.entities())
    }

    private fun incomplete() = FileProblem("ข้อมูลในไฟล์สำรองไม่ครบ จึงยังไม่ได้เปลี่ยนอะไร ข้อมูลเดิมยังอยู่ครบ", "The backup is incomplete. Nothing was changed.")

    private fun columns(s: SupportSQLiteDatabase, table: String): List<String> =
        s.query("PRAGMA table_info(`$table`)").use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }

    private fun dump(s: SupportSQLiteDatabase, table: String): TableDump = s.query("SELECT * FROM `$table`").use { c ->
        val rows = ArrayList<List<Any?>>(c.count)
        while (c.moveToNext()) rows += List(c.columnCount) { i ->
            when (c.getType(i)) { Cursor.FIELD_TYPE_NULL -> null; Cursor.FIELD_TYPE_INTEGER -> c.getLong(i); else -> c.getString(i) }
        }
        TableDump(table, c.columnNames.toList(), rows)
    }
}
