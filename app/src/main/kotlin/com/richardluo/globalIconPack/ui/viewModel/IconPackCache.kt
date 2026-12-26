package com.richardluo.globalIconPack.ui.viewModel

import android.app.Application
import android.content.ComponentCallbacks
import android.content.ComponentName
import android.content.res.Configuration
import android.util.Log
import androidx.collection.lruCache
import com.richardluo.globalIconPack.ui.model.AppCompIcon
import com.richardluo.globalIconPack.ui.model.IconEntryWithPack
import com.richardluo.globalIconPack.ui.model.IconPack
import com.richardluo.globalIconPack.utils.Logger.TAG
import com.richardluo.globalIconPack.utils.getOrNull

class IconPackCache(private val context: Application) {
  private val iconPackCache =
    lruCache<String, IconPack>(
      8,
      create = { IconPack(context, it) },
    )

  operator fun get(pack: String) = iconPackCache[pack]!!

  /** Returns null if the pack is not installed. */
  fun getOrNull(pack: String) = runCatching { get(pack) }.getOrNull { Log.e(TAG, "", it) }

  fun delete(pack: String) {
    iconPackCache.remove(pack)
  }

  fun updateResource() {
    for (pack in iconPackCache.snapshot().values) pack.updateResources()
  }
}

/** Find icons in [iconPacks] for apps without an icon, the first pack takes precedence. */
fun Array<List<AppCompIcon>>.findMissingIcons(
  iconPacks: List<IconPack>
): Map<ComponentName, IconEntryWithPack> = buildMap {
  for (icons in this@findMissingIcons) for ((info, entry) in icons) {
    if (entry != null) continue
    val cn = info.componentName
    val newEntry = iconPacks.firstNotNullOfOrNull { iconPack ->
      iconPack.getIconEntry(cn)?.let { IconEntryWithPack(it, iconPack) }
    }
    if (newEntry != null) put(cn, newEntry)
  }
}

fun createIconPackCacheWithThemeAware(context: Application) =
  IconPackCache(context).apply {
    context.registerComponentCallbacks(
      object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) {
          this@apply.updateResource()
        }

        @Deprecated("Deprecated in Java") override fun onLowMemory() {}
      }
    )
  }
