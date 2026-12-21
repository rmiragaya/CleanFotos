package com.ropa.cleanfotos.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ropa.cleanfotos.Choice
import com.ropa.cleanfotos.ReviewLog

class LocalReviewLog(context: Context) : SQLiteOpenHelper(context, "review.db", null, 1), ReviewLog {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE decisions (
                position INTEGER PRIMARY KEY,
                photo_key TEXT NOT NULL UNIQUE,
                marked INTEGER NOT NULL CHECK (marked IN (0,1))
            )""",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
        error("Missing migration from $oldVersion to $newVersion")

    override fun read(): Map<String, Choice> = buildMap {
        readableDatabase.rawQuery(
            "SELECT photo_key, marked FROM decisions ORDER BY position", null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                put(cursor.getString(0), if (cursor.getInt(1) == 1) Choice.MARK else Choice.KEEP)
            }
        }
    }

    override fun record(key: String, choice: Choice) {
        val values = ContentValues().apply {
            put("photo_key", key)
            put("marked", if (choice == Choice.MARK) 1 else 0)
        }
        check(writableDatabase.replaceOrThrow("decisions", null, values) != -1L)
    }

    override fun forget(keys: Collection<String>) {
        if (keys.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            keys.forEach { db.delete("decisions", "photo_key = ?", arrayOf(it)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun forgetKept() {
        writableDatabase.delete("decisions", "marked = 0", null)
    }
}
