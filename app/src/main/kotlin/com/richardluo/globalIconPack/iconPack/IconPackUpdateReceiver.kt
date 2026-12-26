package com.richardluo.globalIconPack.iconPack

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.richardluo.globalIconPack.MyApplication
import com.richardluo.globalIconPack.Pref
import com.richardluo.globalIconPack.get
import com.richardluo.globalIconPack.ui.repo.XposedServiceRepo
import com.richardluo.globalIconPack.ui.viewModel.createIconPackCacheWithThemeAware
import com.richardluo.globalIconPack.utils.Logger.TAG
import com.richardluo.globalIconPack.utils.SingletonManager.get
import com.richardluo.globalIconPack.utils.WorldPreference
import com.richardluo.globalIconPack.utils.runCatchingToast
import kotlin.getValue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class IconPackUpdateReceiver : BroadcastReceiver() {
  private val iconPackDB by get { IconPackDB(MyApplication.context) }
  private val iconPackCache by get { createIconPackCacheWithThemeAware(MyApplication.context) }

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_PACKAGE_REPLACED) return
    val pack = intent.data?.schemeSpecificPart ?: return

    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        // This broadcast may have just started the process, wait for the xposed service to bind
        val service =
          withTimeoutOrNull(5.seconds) { XposedServiceRepo.service.filterNotNull().first() }
        if (service == null) {
          Log.e(TAG, "Xposed service isn't available, $pack is not updated")
          return@launch
        }
        runCatchingToast(context) {
          val iconPack = WorldPreference.getInApp(service).get(Pref.ICON_PACK)
          // Icons can also be picked from other packs
          if (pack == iconPack || iconPackDB.isPackUsedBy(iconPack, pack)) {
            // The cached one still holds the icons and resource ids of the old version
            iconPackCache.delete(pack)
            iconPackDB.onIconPackChange(iconPackCache[iconPack])
          }
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
