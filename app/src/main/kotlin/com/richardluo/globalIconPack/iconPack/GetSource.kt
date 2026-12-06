package com.richardluo.globalIconPack.iconPack

import android.app.Application
import android.content.ComponentCallbacks
import android.content.res.Configuration
import com.richardluo.globalIconPack.MODE_PROVIDER
import com.richardluo.globalIconPack.MODE_SHARE
import com.richardluo.globalIconPack.Pref
import com.richardluo.globalIconPack.get
import com.richardluo.globalIconPack.iconPack.model.IconPackConfig
import com.richardluo.globalIconPack.iconPack.source.BootNotCompleted
import com.richardluo.globalIconPack.iconPack.source.EmptySource
import com.richardluo.globalIconPack.iconPack.source.LocalSource
import com.richardluo.globalIconPack.iconPack.source.ProviderNotReady
import com.richardluo.globalIconPack.iconPack.source.RemoteSource
import com.richardluo.globalIconPack.iconPack.source.ShareSource
import com.richardluo.globalIconPack.iconPack.source.Source
import com.richardluo.globalIconPack.reflect.ActivityThread
import com.richardluo.globalIconPack.utils.Logger.log
import com.richardluo.globalIconPack.utils.Logger.logE
import com.richardluo.globalIconPack.utils.WorldPreference
import com.richardluo.globalIconPack.utils.before
import com.richardluo.globalIconPack.utils.classOf
import com.richardluo.globalIconPack.utils.hook
import com.richardluo.globalIconPack.utils.method
import com.richardluo.globalIconPack.xposed.Hook
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModuleInterface
import kotlin.concurrent.thread

@Volatile private var sc: Source? = null
private val initLock = Any()

/**
 * The source is created once by [InitSourceHook] before the app's code runs, so this only reads the
 * result. Never initialize here: hooks that fire while ActivityThread.acquireProvider() holds the
 * provider lock must not touch Settings/SQLite.
 */
fun getSC(): Source? = sc

context(xposed: XposedInterface)
private fun ensureSC() {
  sc?.let {
    return
  }
  synchronized(initLock) {
    if (sc == null) initSC()
  }
}

context(xposed: XposedInterface)
private fun retryInitSC() {
  thread(name = "GIP-InitSource") {
    var delay = 1000L
    val deadline = System.currentTimeMillis() + 3 * 60 * 1000
    while (sc == null && System.currentTimeMillis() < deadline) {
      try {
        ensureSC()
      } catch (_: BootNotCompleted) {
        // sys.boot_completed is not set yet
      } catch (_: ProviderNotReady) {
        // IconPackProvider is not ready yet
      } catch (t: Throwable) {
        logE(t)
        return@thread
      }
      if (sc != null) return@thread
      Thread.sleep(delay)
      delay = (delay * 2).coerceAtMost(30_000L)
    }
  }
}

context(xposed: XposedInterface)
private fun initSC() {
  val context = ActivityThread.currentApplication() ?: error("Application is not available")
  val pref = WorldPreference.get()
  val pack = pref.get(Pref.ICON_PACK)
  val config = IconPackConfig(pref)
  sc =
    if (pack.isEmpty()) {
      log("No icon pack is set")
      EmptySource()
    } else
      when (pref.get(Pref.MODE)) {
        MODE_SHARE -> ShareSource(context, xposed, pack, config)
        MODE_PROVIDER -> RemoteSource(context, xposed, pack, config)
        else -> LocalSource(context, xposed, pack, config)
      }
  context.registerComponentCallbacks(
    object : ComponentCallbacks {
      override fun onConfigurationChanged(newConfig: Configuration) {
        sc?.updateResources()
      }

      @Deprecated("Deprecated in Java") override fun onLowMemory() {}
    },
  )
}

class InitSourceHook : Hook {
  context(xposed: XposedInterface)
  override fun onHookApp(param: XposedModuleInterface.PackageReadyParam) {
    classOf("android.app.Instrumentation", param)
      ?.method("callApplicationOnCreate", Application::class.java)
      ?.hook {
        before {
          try {
            ensureSC()
          } catch (_: BootNotCompleted) {
            retryInitSC()
          } catch (_: ProviderNotReady) {
            retryInitSC()
          } catch (t: Throwable) {
            logE(t)
          }
        }
      }
  }
}
