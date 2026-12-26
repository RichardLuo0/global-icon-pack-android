package com.richardluo.globalIconPack.ui.viewModel

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import com.richardluo.globalIconPack.AppPref
import com.richardluo.globalIconPack.MODE_PROVIDER
import com.richardluo.globalIconPack.MODE_SHARE
import com.richardluo.globalIconPack.Pref
import com.richardluo.globalIconPack.R
import com.richardluo.globalIconPack.get
import com.richardluo.globalIconPack.iconPack.BootReceiver
import com.richardluo.globalIconPack.iconPack.IconPackDB
import com.richardluo.globalIconPack.iconPack.IconPackUpdateReceiver
import com.richardluo.globalIconPack.iconPack.KeepAliveService
import com.richardluo.globalIconPack.iconPack.source.ShareSource
import com.richardluo.globalIconPack.ui.repo.IconPackApps
import com.richardluo.globalIconPack.ui.repo.XposedServiceRepo
import com.richardluo.globalIconPack.utils.AppPreference
import com.richardluo.globalIconPack.utils.ContextVM
import com.richardluo.globalIconPack.utils.ILoadable
import com.richardluo.globalIconPack.utils.Loadable
import com.richardluo.globalIconPack.utils.MapPreferences
import com.richardluo.globalIconPack.utils.SingletonManager.get
import com.richardluo.globalIconPack.utils.WorldPreference
import com.richardluo.globalIconPack.utils.preferences
import com.richardluo.globalIconPack.utils.runCatchingToast
import com.richardluo.globalIconPack.utils.throwOnFail
import com.topjohnwu.superuser.Shell
import java.io.File
import kotlin.Pair
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.zhanghai.compose.preference.Preferences

class MainVM(context: Application) : ContextVM(context), ILoadable by Loadable() {
  private val iconPackDB by get { IconPackDB(context) }
  // Hold a strong reference to icon pack cache so it never gets recycled before MainVM is destroyed
  private val iconPackCache = get { createIconPackCacheWithThemeAware(context) }.value

  val sharedPrefFlow =
    XposedServiceRepo.service
      .map {
        it?.let {
          context(it) {
            runCatching { WorldPreference.getInApp() }.getOrNull()
          }
        }
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  private val prefLoaded = CompletableDeferred<Unit>()

  val prefFlow =
    MutableStateFlow<Preferences>(MapPreferences()).apply {
      sharedPrefFlow
        .filterNotNull()
        .onEach {
          value = it.preferences
          prefLoaded.complete(Unit)
        }
        .launchIn(viewModelScope)
      onEach { sharedPrefFlow.value?.preferences = it }.launchIn(viewModelScope)
    }

  init {
    flow {
      // Skip the initial empty preferences. They look like local mode, which would stop the service
      // and disable the receivers on every launch.
      prefLoaded.await()
      emitAll(prefFlow)
    }
      .distinctUntilChangedBy { Pair(it.get(Pref.MODE), it.get(Pref.ICON_PACK)) }
      .onEach { pref ->
        val mode = pref.get(Pref.MODE)
        val pack = pref.get(Pref.ICON_PACK)
        runLoading {
          when (mode) {
            MODE_SHARE -> {
              KeepAliveService.stopForeground(context)
              startOnBoot(false)
              updateDBIfPackUpdated(true)
              runCatchingToast(
                context,
                { context.getString(R.string.general_error_onShareMode) + ":" + it.message },
                {
                  // Only when enabling it for the first time. Don't abandon a working share db
                  // because of a temporary error, e.g. root is not granted this time.
                  if (!AppPreference.getInApp().get(AppPref.PATH).isShareDB()) {
                    revertToDefaultDB()
                    prefFlow.update {
                      it.toMutablePreferences().apply { set(Pref.MODE.key, MODE_PROVIDER) }
                    }
                  }
                },
              ) {
                val shareDB = createShareDB()
                resetDBPermission(shareDB)
                updateDB(pack)
                AppPreference.getInApp().edit { putString(AppPref.PATH.key, shareDB) }
              }
            }
            MODE_PROVIDER -> {
              KeepAliveService.startForeground(context)
              startOnBoot(true)
              updateDBIfPackUpdated(true)
              runCatchingToast(
                context,
                onFailure = { revertToDefaultDB() },
              ) {
                resetDBPermission(AppPreference.getInApp().get(AppPref.PATH))
              }
              updateDB(pack)
            }
            else -> {
              KeepAliveService.stopForeground(context)
              startOnBoot(false)
              updateDBIfPackUpdated(false)
            }
          }
        }
      }
      .flowOn(Dispatchers.IO)
      .launchIn(viewModelScope)
  }

  fun applyIconPack(pack: String) {
    viewModelScope.launch {
      // Changes made before the preferences are loaded will be overwritten
      prefLoaded.await()
      prefFlow.update { it.toMutablePreferences().apply { set(Pref.ICON_PACK.key, pack) } }
      Toast.makeText(context, R.string.info_iconPackApplied, Toast.LENGTH_LONG).show()
    }
  }

  private fun revertToDefaultDB() {
    iconPackDB.migrate(AppPref.PATH.def) {}
    AppPreference.getInApp().edit { remove(AppPref.PATH.key) }
  }

  private fun createShareDB(): String {
    val shareDB =
      AppPreference.getInApp().get(AppPref.PATH).takeIf { it.isShareDB() }
        ?: ShareSource.DATABASE_PATH
    val shareDBFile = File(shareDB)
    val parent = shareDBFile.parent
    if (!shareDBFile.exists()) {
      iconPackDB.migrate(shareDB) { oldDBFile ->
        val oldDB = oldDBFile!!.path
        Shell.cmd(
            "set -e",
            "mkdir -p $parent",
            "if [ -f $oldDB ]; then cp $oldDB $shareDB; fi",
            "if ! [ -f $shareDB ]; then touch $shareDB; fi",
            "if [ -f $oldDB ]; then rm $oldDB; fi",
          )
          .exec()
          .throwOnFail("Error when creating share DB")
      }
    } else if (iconPackDB.databaseName != shareDB) {
      // The share db outlives this app, e.g. after a reinstall. Switch to it, otherwise the updates
      // go to the default db, which the hooked apps never read.
      iconPackDB.migrate(shareDB) {}
    }
    return shareDB
  }

  private fun resetDBPermission(db: String) {
    if (!db.isShareDB()) return
    val dbFile = File(db)
    val parent = dbFile.parent!!
    // Not guarded by isAllFilesUsable(): the db is read by the hooked system processes, and this
    // app can always read it regardless of whether they can, so its own access proves nothing.

    Shell.cmd(
        "set -e",
        "if ! [ -f $db ]; then touch $db; fi",
        // chcon accepts a type the running policy does not define and writes it anyway, leaving
        // an unresolvable label that denies every domain. Frameworks also disagree on the name,
        // so use the first type this policy actually knows rather than hardcoding one. The
        // previously hardcoded type is tried first so setups it already works on are untouched.
        $$"context=",
        $$"for t in gip_file lsposed_file xposed_data magisk_file; do if echo -n \"u:object_r:$t:s0\" > /sys/fs/selinux/context 2>/dev/null; then context=\"u:object_r:$t:s0\"; break; fi; done",
        $$"chown 9999:9999 $$parent && chmod 0777 $$parent",
        $$"if [ -n \"$context\" ]; then chcon \"$context\" $$parent; fi",
        $$"for file in $$parent/*; do chown 9999:9999 $file && chmod 0666 $file; if [ -n \"$context\" ]; then chcon \"$context\" $file; fi; done",
      )
      .exec()
      .throwOnFail("Database permission setting failed")
    // Check again. This only proves the db is not broken for this app, the hooked processes rely
    // on the SELinux type above.
    if (!dbFile.exists() || !isAllFilesUsable(parent))
      throw Exception("Unable to read and write after resetting permission!")
  }

  private fun isAllFilesUsable(folder: String) =
    File(folder).listFiles()?.all { it.canRead() && it.canWrite() } == true

  private fun String.isShareDB() = startsWith(File.separatorChar)

  private fun startOnBoot(enable: Boolean = true) {
    context.packageManager.setComponentEnabledSetting(
      ComponentName(context, BootReceiver::class.java),
      if (enable) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
      else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
      PackageManager.DONT_KILL_APP,
    )
  }

  private fun updateDBIfPackUpdated(enable: Boolean = true) {
    context.packageManager.setComponentEnabledSetting(
      ComponentName(context, IconPackUpdateReceiver::class.java),
      if (enable) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
      else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
      PackageManager.DONT_KILL_APP,
    )
  }

  private suspend fun updateDB(pack: String) {
    runCatchingToast(context) {
      if (pack.isEmpty()) return
      iconPackCache.delete(pack)
      iconPackDB.onIconPackChange(iconPackCache[pack], IconPackApps.get().keys)
    }
  }
}
