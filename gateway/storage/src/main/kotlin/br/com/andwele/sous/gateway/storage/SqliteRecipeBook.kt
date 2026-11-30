package br.com.andwele.sous.gateway.storage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.recipe.Recipe
import br.com.andwele.sous.core.domain.recipe.RecipeBook
import br.com.andwele.sous.core.domain.recipe.SavedRecipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Saved recipes in the platform SQLite, so the app ships no database library. One table; the recipe itself is a
 * JSON document (see [toJson]), keyed by [titleKey] so saving the same dish again replaces it.
 */
class SqliteRecipeBook(cContext: Context, sFileName: String = DATABASE_FILE) : RecipeBook {
    private val cHelper = Helper(cContext.applicationContext, sFileName)

    override suspend fun save(tRecipe: Recipe): Outcome<SavedRecipe> = io { cDb ->
        val cRow = ContentValues().apply {
            put(COLUMN_KEY, titleKey(tRecipe.sTitle))
            put(COLUMN_BODY, tRecipe.toJson())
            put(COLUMN_SAVED_AT, System.currentTimeMillis())
        }
        val lId = cDb.insertWithOnConflict(TABLE, null, cRow, SQLiteDatabase.CONFLICT_REPLACE)
        if (lId < 0) Outcome.Failure(FailureReason.UNKNOWN) else Outcome.Success(SavedRecipe(lId = lId, tRecipe = tRecipe))
    }

    override suspend fun list(): Outcome<List<SavedRecipe>> = io { cDb ->
        Outcome.Success(query(cDb, sWhere = null, saArgs = null))
    }

    override suspend fun find(sQuery: String): Outcome<SavedRecipe?> = io { cDb ->
        val sKey = titleKey(sQuery)
        // An empty pattern would match every recipe.
        if (sKey.isEmpty()) return@io Outcome.Success(null)
        val sPattern = "%" + sKey.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        Outcome.Success(query(cDb, sWhere = "$COLUMN_KEY LIKE ? ESCAPE '\\'", saArgs = arrayOf(sPattern)).firstOrNull())
    }

    override suspend fun delete(lId: Long): Outcome<Unit> = io { cDb ->
        cDb.delete(TABLE, "$COLUMN_ID = ?", arrayOf(lId.toString()))
        Outcome.Success(Unit)
    }

    private fun query(cDb: SQLiteDatabase, sWhere: String?, saArgs: Array<String>?): List<SavedRecipe> =
        cDb.query(TABLE, arrayOf(COLUMN_ID, COLUMN_BODY), sWhere, saArgs, null, null, "$COLUMN_SAVED_AT DESC, $COLUMN_ID DESC")
            .use { cCursor ->
                buildList {
                    while (cCursor.moveToNext()) {
                        recipeOf(cCursor.getString(1))?.let { add(SavedRecipe(lId = cCursor.getLong(0), tRecipe = it)) }
                    }
                }
            }

    private suspend fun <T> io(fnBlock: (SQLiteDatabase) -> Outcome<T>): Outcome<T> = withContext(Dispatchers.IO) {
        try {
            fnBlock(cHelper.writableDatabase)
        } catch (eDatabase: SQLiteException) {
            Outcome.Failure(FailureReason.UNAVAILABLE)
        }
    }

    private class Helper(cContext: Context, sFileName: String) :
        SQLiteOpenHelper(cContext, sFileName, null, SCHEMA_VERSION) {
        override fun onCreate(cDb: SQLiteDatabase) {
            cDb.execSQL(
                "CREATE TABLE $TABLE ($COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT, $COLUMN_KEY TEXT NOT NULL UNIQUE, " +
                    "$COLUMN_BODY TEXT NOT NULL, $COLUMN_SAVED_AT INTEGER NOT NULL)",
            )
        }

        // Version 1 is the only schema so far; the next one adds its migration here.
        override fun onUpgrade(cDb: SQLiteDatabase, iOld: Int, iNew: Int) = Unit
    }
}

const val DATABASE_FILE = "sous.db"
private const val SCHEMA_VERSION = 1
private const val TABLE = "recipes"
private const val COLUMN_ID = "id"
private const val COLUMN_KEY = "title_key"
private const val COLUMN_BODY = "body"
private const val COLUMN_SAVED_AT = "saved_at"
