package com.richardluo.globalIconPack.xposed

import com.richardluo.globalIconPack.BuildConfig
import com.richardluo.globalIconPack.Pref
import com.richardluo.globalIconPack.get
import com.richardluo.globalIconPack.iconPack.InitSourceHook
import com.richardluo.globalIconPack.utils.Logger
import com.richardluo.globalIconPack.utils.WorldPreference
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.util.concurrent.atomic.AtomicBoolean

class XposedMain : XposedModule() {
  // onPackageReady() is dispatched again for the first package whenever its LoadedApk is updated,
  // e.g. when switching users changes the overlays. Hooking again would stack the hooks and apply
  // the icon fallback once more each time.
  private val hooked = AtomicBoolean(false)

  init {
    Logger.init(this)
  }

  override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
    BypassShortcutPermission.onHookSystem(param)
    BypassQueryPackage.onHookSystem(param)
    BypassCrossUserPermission.onHookSystem(param)
  }

  override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
    if (!param.isFirstPackage) return
    if (param.packageName == BuildConfig.APPLICATION_ID) return

    val pref = WorldPreference.get()
    if (!hooked.compareAndSet(false, true)) return
    val hookList =
      listOfNotNull(
        InitSourceHook(),
        ReplaceIcon(
          pref.get(Pref.SHORTCUT),
          pref.get(Pref.FORCE_ACTIVITY_ICON_FOR_TASK),
          pref.get(Pref.NON_ADAPTIVE_SCALE),
          pref.get(Pref.FORCE_MONOCHROME),
        ),
        NoForceShape(true),
        if (pref.get(Pref.NO_SHADOW)) NoShadow() else null,
        if (pref.get(Pref.FORCE_LOAD_CLOCK_AND_CALENDAR))
          CalendarAndClockHook(pref.get(Pref.CLOCK_USE_FALLBACK_MASK))
        else null,
        if (pref.get(Pref.RELOAD_ICON_ON_THEME_CHANGE)) ReloadIconOnThemeChange() else null,
        ReplaceDragIconMask(),
      )
    hookList.forEachCatching { it.onHookApp(param) }
    when (param.packageName) {
      "com.android.launcher3",
      Pref.PIXEL_LAUNCHER_PACKAGE.def,
      pref.get(Pref.PIXEL_LAUNCHER_PACKAGE) ->
        hookList.forEachCatching { it.onHookPixelLauncher(param) }
      "com.android.systemui" -> hookList.forEachCatching { it.onHookSystemUI(param) }
      "com.android.settings" -> hookList.forEachCatching { it.onHookSettings(param) }
    }
  }

  // A failed hook should not prevent the others from being installed
  private inline fun List<Hook>.forEachCatching(block: (Hook) -> Unit) = forEach { hook ->
    runCatching { block(hook) }.onFailure { Logger.logE(it) }
  }
}
