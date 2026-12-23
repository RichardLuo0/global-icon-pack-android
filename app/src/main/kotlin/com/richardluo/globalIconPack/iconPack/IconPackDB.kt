package com.richardluo.globalIconPack.iconPack

import android.app.Application
import android.content.ComponentName
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.database.MergeCursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.OpenParams
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.compose.ui.util.fastJoinToString
import com.richardluo.globalIconPack.AppPref
import com.richardluo.globalIconPack.get
import com.richardluo.globalIconPack.iconPack.model.FallbackSettings
import com.richardluo.globalIconPack.iconPack.model.IconEntry
import com.richardluo.globalIconPack.iconPack.model.IconEntry.Type
import com.richardluo.globalIconPack.ui.model.IconPack
import com.richardluo.globalIconPack.ui.viewModel.createIconPackCacheWithThemeAware
import com.richardluo.globalIconPack.utils.AppPreference
import com.richardluo.globalIconPack.utils.Logger.TAG
import com.richardluo.globalIconPack.utils.SQLiteOpenHelper
import com.richardluo.globalIconPack.utils.SingletonManager
import com.richardluo.globalIconPack.utils.flowTrigger
import com.richardluo.globalIconPack.utils.tryEmit
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class IconPackDB(
  private val context: Application,
  path: String = AppPreference.getInApp().get(AppPref.PATH),
  openFlags: Int = SQLiteDatabase.OPEN_READWRITE,
) :
  SQLiteOpenHelper(
    context.createDeviceProtectedStorageContext(),
    path,
    8,
    0,
    OpenParams.Builder().setOpenFlags(openFlags).apply {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setJournalMode("MEMORY")
    },
  ) {
  val iconsUpdateFlow: Flow<*>
    field = flowTrigger()

  val modifiedUpdateFlow: Flow<*>
    field = flowTrigger()

  init {
    when (openFlags) {
      SQLiteDatabase.OPEN_READONLY ->
        if (!readable()) throw Exception("DB file can not be read: $path")
      else -> if (!writable()) throw Exception("DB file can not be read and write: $path")
    }
  }

  override fun onCreate(db: SQLiteDatabase) {}

  fun onIconPackChange(iconPack: IconPack, installedPacks: Set<String>) {
    writableDatabase.transaction {
      ensureTable()
      // The pack in use may not declare any of the known intents, never drop its table
      if (!update(installedPacks + iconPack.pack)) return@transaction
      if (!update(iconPack)) return@transaction
      // Send update
      Log.i(TAG, "Database: ${iconPack.pack} updated")
      iconsUpdateFlow.tryEmit()
    }
  }

  fun onIconPackChange(iconPack: IconPack) {
    writableDatabase.transaction {
      ensureTable()
      if (!update(iconPack)) return@transaction
      // Send update
      Log.i(TAG, "Database: ${iconPack.pack} updated")
      iconsUpdateFlow.tryEmit()
    }
  }

  private fun SQLiteDatabase.ensureTable() {
    execSQL(
      "CREATE TABLE IF NOT EXISTS 'iconPack' (pack TEXT PRIMARY KEY NOT NULL, fallback BLOB NOT NULL, updateAt NUMERIC NOT NULL, modified INTEGER NOT NULL DEFAULT FALSE)",
    )
  }

  private fun SQLiteDatabase.update(installedPacks: Set<String>): Boolean {
    // Delete uninstalled packs
    val packSet = installedPacks.joinToString(", ") { "'$it'" }
    delete("iconPack", "pack not in ($packSet)", null)
    // Drop uninstalled pack tables
    val packTables = installedPacks.map { pt(it) }.toSet()
    foreachPackTable { if (!packTables.contains("'$it'")) execSQL("DROP TABLE '$it'") }
    return true
  }

  private fun SQLiteDatabase.update(iconPack: IconPack): Boolean {
    val pack = iconPack.pack
    // Update pack
    val packTable = pt(pack)
    // Check update time
    val lastUpdateTime = getLastUpdateTime(pack)
    if (lastUpdateTime == null) {
      Log.i(TAG, "can not get lastUpdateTime for $pack")
      return false
    }
    // Create tables
    execSQL(
      "CREATE TABLE IF NOT EXISTS $packTable (packageName TEXT NOT NULL, className TEXT NOT NULL, entry BLOB NOT NULL, pack TEXT NOT NULL DEFAULT '', id INTEGER NOT NULL DEFAULT 0)",
    )
    execSQL(
      "CREATE UNIQUE INDEX IF NOT EXISTS '${pack}_componentName' ON $packTable (packageName, className)",
    )
    execSQL("CREATE INDEX IF NOT EXISTS '${pack}_packageName' ON $packTable (packageName)")
    // Icons can also be picked from other packs. Their resource ids are stored as well, so they
    // have to be updated together with those packs.
    val entryPacks =
      rawQuery("SELECT DISTINCT pack FROM $packTable WHERE pack!=''", null).useMap {
        it.getString(0)
      }
    val (installedEntryPacks, missingEntryPacks) =
      entryPacks.map { it to getLastUpdateTime(it) }.partition { it.second != null }
    val latestUpdateTime =
      installedEntryPacks.maxOfOrNull { it.second ?: 0L }?.coerceAtLeast(lastUpdateTime)
        ?: lastUpdateTime
    // Is modified
    val modified =
      rawQuery("select DISTINCT updateAt, modified from iconPack where pack=?", arrayOf(pack))
        .useFirstRow {
          if (missingEntryPacks.isEmpty() && latestUpdateTime < it.getLong(0)) return false
          it.getInt(1) != 0
        } == true
    // Remove icons of uninstalled packs, so the original ones are inserted back
    missingEntryPacks.forEach { delete(packTable, "pack=?", arrayOf(it.first)) }
    // Drop the cached resources, they may belong to the old version
    val iconPackCache = SingletonManager.get { createIconPackCacheWithThemeAware(context) }.value
    installedEntryPacks.forEach { iconPackCache.delete(it.first) }
    // If not modified, delete everything
    if (!modified) delete(pt(pack), null, null)
    // Insert icons
    insertIcons(this, pack, iconPack.iconEntryMap.asIterable())
    // Update id
    updateIconId(this, iconPack)
    // Insert fallback
    insertFallbackSettings(this, pack, FallbackSettings(iconPack.info))
    return true
  }

  private fun getLastUpdateTime(pack: String) = runCatching {
    context.packageManager.getPackageInfo(pack, 0)
  }
    .getOrNull()
    ?.lastUpdateTime

  fun getFallbackSettings(pack: String) =
    readableDatabase.query(
      "iconPack",
      arrayOf("fallback"),
      "pack=?",
      arrayOf(pack),
      null,
      null,
      null,
      "1",
    )

  private fun insertFallbackSettings(db: SQLiteDatabase, pack: String, fs: FallbackSettings) {
    if (
      db.query("iconPack", null, "pack=?", arrayOf(pack), null, null, null, "1").use {
        it.count > 0
      }
    )
      db.update(
        "iconPack",
        ContentValues().apply {
          put("fallback", fs.toByteArray())
          put("updateAt", System.currentTimeMillis())
        },
        "pack=?",
        arrayOf(pack),
      )
    else
      db.insert(
        "iconPack",
        null,
        ContentValues().apply {
          put("pack", pack)
          put("fallback", fs.toByteArray())
          put("updateAt", System.currentTimeMillis())
        },
      )
  }

  fun setPackModified(pack: String, modified: Boolean = true) {
    writableDatabase.transaction {
      update(
        "iconPack",
        ContentValues().apply { put("modified", modified) },
        "pack=?",
        arrayOf(pack),
      )
      modifiedUpdateFlow.tryEmit()
    }
  }

  fun isPackModified(pack: String) =
    readableDatabase
      .query("iconPack", arrayOf("modified"), "pack=?", arrayOf(pack), null, null, null, "1")
      .useFirstRow { it.getInt(0) != 0 } == true

  /** Whether [pack] contains icons picked from [entryPack]. */
  fun isPackUsedBy(pack: String, entryPack: String): Boolean {
    val db = readableDatabase
    val hasTable =
      db
        .rawQuery(
          "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",
          arrayOf("pack/$pack"),
        )
        .useFirstRow { true } == true
    return hasTable &&
      db
        .rawQuery("SELECT 1 FROM ${pt(pack)} WHERE pack=? LIMIT 1", arrayOf(entryPack))
        .useFirstRow { true } == true
  }

  enum class GetIconCol {
    Index,
    Entry,
    Pack,
    Id,
    Fallback,
  }

  private fun getIconExact(pack: String, cnList: List<ComponentName>) =
    readableDatabase.rawQueryList(
      "SELECT entry, pack, id FROM ${pt(pack)} WHERE packageName=? AND className=? LIMIT 1",
      cnList,
    ) {
      add(it.packageName)
      add(it.className)
    }

  private fun getIconFallback(pack: String, cnList: List<ComponentName>) =
    readableDatabase.rawQueryList(
      "SELECT * FROM ( " +
        "SELECT entry, pack, id, 0 AS fallback FROM ${pt(pack)} WHERE packageName=? AND className=? " +
        "UNION ALL " +
        "SELECT entry, pack, id, 1 AS fallback FROM ${pt(pack)} WHERE packageName=? AND className='' " +
        ") ORDER BY fallback LIMIT 1",
      cnList,
    ) {
      add(it.packageName)
      add(it.className)
      add(it.packageName)
    }

  fun getIcon(pack: String, cnList: List<ComponentName>, fallback: Boolean = false) =
    if (fallback) getIconFallback(pack, cnList) else getIconExact(pack, cnList)

  enum class GetAllIconsCol {
    Index,
    PackageName,
    ClassName,
    Entry,
    Pack,
    Id,
  }

  fun getAllIcons(pack: String, packageNameList: List<String>) =
    readableDatabase.rawQueryList(
      "SELECT packageName, className, entry, pack, id FROM ${pt(pack)} WHERE packageName=?",
      packageNameList,
    ) {
      add(it)
    }

  private fun insertIcons(
    db: SQLiteDatabase,
    pack: String,
    icons: Iterable<Map.Entry<ComponentName, IconEntry>>,
  ) {
    val insertIcon =
      db.compileStatement(
        "INSERT OR IGNORE INTO ${pt(pack)} (packageName, className, entry) VALUES(?, ?, ?)",
      )
    icons.forEach { icon ->
      insertIcon.apply {
        val cn = icon.key
        clearBindings()
        bindString(1, cn.packageName)
        bindString(2, cn.className)
        bindBlob(3, icon.value.toByteArray())
        execute()
      }
    }
  }

  private fun getId(type: Type, name: String, iconPack: IconPack): Int? {
    return iconPack
      .getDrawableId(
        when (type) {
          Type.Normal,
          Type.Clock -> name
          else -> return 0
        },
      )
      .takeIf { it != 0 }
  }

  private fun updateIconId(db: SQLiteDatabase, iconPack: IconPack, packageName: String? = null) {
    val iconPackCache = SingletonManager.get { createIconPackCacheWithThemeAware(context) }.value
    val packTable = pt(iconPack.pack)
    val updateId = db.compileStatement("UPDATE $packTable SET id=? WHERE ROWID=?")
    val staleRowIds = mutableListOf<Long>()
    if (packageName == null) iconPack.preloadDrawableIds()
    db
      .query(
        packTable,
        arrayOf("ROWID", "entry", "pack"),
        packageName?.let { "packageName=?" },
        packageName?.let { arrayOf(it) },
        null,
        null,
        null,
      )
      .useEachRow { c ->
        val rowId = c.getInt(0)
        val entry = c.getBlob(1)
        val pack = c.getString(2)
        DataInputStream(ByteArrayInputStream(entry)).use {
          val type = Type.entries[it.readByte().toInt()]
          val name = it.readUTF()
          // The other pack may have been uninstalled
          val entryIconPack = if (pack.isNotEmpty()) iconPackCache.getOrNull(pack) else iconPack
          val id = entryIconPack?.let { getId(type, name, entryIconPack) }
          if (id == null) {
            // Deleting here would shrink the result set this cursor is still walking:
            // SQLiteCursor caches the row count from the first window fill and re-runs the
            // query on every refill, so a shrunken result set makes the next read throw.
            // Collect and delete once the cursor is closed.
            staleRowIds.add(rowId.toLong())
            return@use
          }
          updateId.apply {
            clearBindings()
            bindLong(1, id.toLong())
            bindLong(2, rowId.toLong())
            execute()
          }
        }
      }
    if (staleRowIds.isNotEmpty()) {
      val deleteId = db.compileStatement("DELETE FROM $packTable WHERE ROWID=?")
      staleRowIds.forEach {
        deleteId.apply {
          clearBindings()
          bindLong(1, it)
          execute()
        }
      }
    }
  }

  fun insertOrUpdateIcon(
    pack: String,
    cn: ComponentName,
    entry: IconEntry,
    entryIconPack: IconPack,
  ) {
    val entryPack = entryIconPack.pack
    val packTable = pt(pack)
    writableDatabase.transaction {
      insertWithOnConflict(
        packTable,
        null,
        ContentValues().apply {
          put("packageName", cn.packageName)
          put("className", cn.className)
          put("entry", entry.toByteArray())
          put("pack", if (entryPack == pack) "" else entryPack)
          put("id", getId(entry.type, entry.name, entryIconPack) ?: return@transaction)
        },
        SQLiteDatabase.CONFLICT_REPLACE,
      )
      setPackModified(pack)
      iconsUpdateFlow.tryEmit()
    }
  }

  fun deleteIcon(pack: String, cn: ComponentName) {
    writableDatabase.transaction {
      delete(pt(pack), "packageName=? AND className=?", arrayOf(cn.packageName, cn.className))
      setPackModified(pack)
      iconsUpdateFlow.tryEmit()
    }
  }

  fun restorePack(iconPack: IconPack) {
    writableDatabase.transaction {
      val pack = iconPack.pack
      delete(pt(pack), null, null)
      insertIcons(this, pack, iconPack.iconEntryMap.asIterable())
      updateIconId(this, iconPack)
      setPackModified(pack, false)
      iconsUpdateFlow.tryEmit()
      modifiedUpdateFlow.tryEmit()
    }
  }

  fun restorePackForPackage(iconPack: IconPack, packageName: String) {
    writableDatabase.transaction {
      val pack = iconPack.pack
      delete(pt(pack), "packageName=?", arrayOf(packageName))
      insertIcons(
        this,
        pack,
        iconPack.iconEntryMap.filter { it.key.packageName == packageName }.asIterable(),
      )
      updateIconId(this, iconPack, packageName)
      iconsUpdateFlow.tryEmit()
    }
  }

  fun clearPackage(iconPack: IconPack, packageName: String) {
    writableDatabase.transaction {
      delete(pt(iconPack.pack), "packageName=?", arrayOf(packageName))
      setPackModified(iconPack.pack)
      iconsUpdateFlow.tryEmit()
    }
  }

  inline fun transaction(crossinline block: IconPackDB.() -> Unit) = writableDatabase.transaction {
    block()
  }

  private fun pt(pack: String) = "'pack/$pack'"

  private fun SQLiteDatabase.foreachPackTable(block: (String) -> Unit) =
    rawQuery("select DISTINCT tbl_name from sqlite_master WHERE tbl_name LIKE ${pt("%")}", null)
      .use { while (it.moveToNext()) block(it.getString(0)) }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    if (oldVersion < 7) {
      runBlocking {
        withContext(Dispatchers.Main) {
          Toast.makeText(
              context,
              "Please clear data, the db version is not compatible.",
              Toast.LENGTH_LONG,
            )
            .show()
        }
      }
      throw Exception("Old version < 7!")
    } else if (oldVersion < 8) {
      val iconPackCache = SingletonManager.get { createIconPackCacheWithThemeAware(context) }.value
      db.foreachPackTable {
        db.execSQL("ALTER TABLE '$it' ADD COLUMN id INTEGER NOT NULL DEFAULT 0")
        // The table of an uninstalled pack will be dropped in update()
        iconPackCache.getOrNull(it.removePrefix("pack/"))?.let { iconPack ->
          updateIconId(db, iconPack)
        }
      }
    }
  }
}

inline fun SQLiteDatabase.transaction(crossinline block: SQLiteDatabase.() -> Unit) =
  try {
    beginTransaction()
    block()
    setTransactionSuccessful()
  } catch (e: Exception) {
    Log.e(TAG, "", e)
    throw e
  } finally {
    endTransaction()
  }

private fun <T> SQLiteDatabase.rawQueryList(
  singleSql: String,
  argList: List<T>,
  indexColumn: String = "index",
  expandArg: MutableList<String>.(T) -> Unit,
): Cursor {
  if (indexColumn.isEmpty()) throw Exception("Empty index column name!")
  if (argList.isEmpty()) return MatrixCursor(arrayOf())
  // SQLite allows at most 500 compound selects, and 999 variables before 3.32 (Android 12)
  val argsPerItem = buildList { expandArg(argList[0]) }.size.coerceAtLeast(1)
  var i = 0
  val cursors =
    argList.chunked((999 / argsPerItem).coerceAtMost(500)).map {
      val sql =
        it.fastJoinToString(" UNION ALL ") {
          "SELECT ${i++} AS '$indexColumn', * FROM ($singleSql)"
        }
      rawQuery(sql, buildList { for (item in it) expandArg(item) }.toTypedArray())
    }
  return MergeCursor(cursors.toTypedArray())
}

inline fun <reified T : Enum<T>> getAsColumnArray() =
  T::class.java.enumConstants!!.let { entries -> Array(entries.size) { entries[it].name } }

fun Cursor.getBlob(enum: Enum<*>): ByteArray = getBlob(enum.ordinal)

fun Cursor.getLong(enum: Enum<*>): Long = getLong(enum.ordinal)

fun Cursor.getString(enum: Enum<*>): String = getString(enum.ordinal)

fun Cursor.getInt(enum: Enum<*>): Int = getInt(enum.ordinal)

inline fun <T> Cursor.useFirstRow(block: (Cursor) -> T): T? = use {
  if (it.moveToFirst()) block(it) else null
}

inline fun Cursor.useEachRow(block: (Cursor) -> Unit) = use {
  if (moveToFirst())
    do {
      block(this)
    } while (moveToNext())
}

inline fun <T> Cursor.useMap(block: (Cursor) -> T): List<T> = use {
  buildList {
    if (moveToFirst()) {
      do {
        add(block(this@useMap))
      } while (moveToNext())
    }
  }
}

inline fun <reified T> Cursor.useMapToArray(
  size: Int,
  indexColumn: Int = 0,
  block: (Int, Cursor) -> T,
) =
  arrayOfNulls<T?>(size).apply {
    useEachRow {
      val id = it.getInt(indexColumn)
      set(id, block(id, it))
    }
  }

inline fun <reified T> Cursor.useMapToArray(
  size: Int,
  indexEnum: Enum<*>,
  block: (Int, Cursor) -> T,
) = useMapToArray(size, indexEnum.ordinal, block)
