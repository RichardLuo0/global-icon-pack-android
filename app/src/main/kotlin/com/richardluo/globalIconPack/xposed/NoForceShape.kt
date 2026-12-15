package com.richardluo.globalIconPack.xposed

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Build
import com.richardluo.globalIconPack.utils.IconHelper
import com.richardluo.globalIconPack.utils.TryHookScope
import com.richardluo.globalIconPack.utils.UnClipAdaptiveIconDrawable
import com.richardluo.globalIconPack.utils.allConstructors
import com.richardluo.globalIconPack.utils.allMethods
import com.richardluo.globalIconPack.utils.asType
import com.richardluo.globalIconPack.utils.classOf
import com.richardluo.globalIconPack.utils.deoptimize
import com.richardluo.globalIconPack.utils.field
import com.richardluo.globalIconPack.utils.hookCompat
import com.richardluo.globalIconPack.utils.method
import com.richardluo.globalIconPack.utils.tryHook
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModuleInterface
import kotlin.math.roundToInt

class NoForceShape(private val drawWholeIconForTransparentBackgroundInSplashScreen: Boolean) :
  Hook {
  context(xposed: XposedInterface)
  override fun onHookSystemUI(param: XposedModuleInterface.PackageReadyParam) {
    // Draw the whole icon even if the background is transparent
    // https://cs.android.com/android/platform/superproject/+/android15-qpr1-release:frameworks/base/libs/WindowManager/Shell/src/com/android/wm/shell/startingsurface/SplashscreenContentDrawer.java;l=676
    if (drawWholeIconForTransparentBackgroundInSplashScreen) {
      tryHook("drawWholeIconForTransparentBackgroundInSplashScreen") {
        tryDo { hookSplashUnclip(param) }
        tryDo { hookIconColor(param) }
        tryDo { hookBgColorTester(param) }
        tryDo { hookSingleColorTester(param) }
      }
    }
  }

  /**
   * Draw the whole UnClipAdaptiveIconDrawable when the shell would otherwise draw only its
   * foreground (which applies the 1.2 scale and the system icon mask).
   *
   * IconProvider.getIcon() is only called on the splash path when the app did not provide its own
   * windowSplashScreenAnimatedIcon, so remembering the returned UnClip here is enough to know the
   * icon is ours. The state is consumed and removed in createIconDrawable(), where the argument is
   * compared with that UnClip's foreground by identity: only the foreground branch is rewritten to
   * the whole icon, and every other case is left untouched.
   */
  context(xposed: XposedInterface)
  private fun TryHookScope<Unit>.TryDoScope.hookSplashUnclip(
    param: XposedModuleInterface.PackageReadyParam,
  ) {
    class SplashIconState(
      val whole: UnClipAdaptiveIconDrawable,
      val foreground: Drawable?,
    )

    val splashIconState = ThreadLocal<SplashIconState?>()

    val iconProvider = classOf("com.android.launcher3.icons.IconProvider", param) ?: fail()
    iconProvider.allMethods("getIcon").hookCompat {
      before { splashIconState.remove() }
      after {
        val whole = result as? UnClipAdaptiveIconDrawable
        if (whole != null) {
          splashIconState.set(SplashIconState(whole, whole.foreground))
        }
      }
    }

    val splashViewBuilder =
      classOf(
        $$"com.android.wm.shell.startingsurface.SplashscreenContentDrawer$SplashViewBuilder",
        param,
      )
        ?: classOf(
          $$"com.android.wm.shell.startingsurface.SplashscreenContentDrawer$StartingWindowViewBuilder",
          param,
        )
        ?: fail()
    val createIconDrawable =
      splashViewBuilder.allMethods("createIconDrawable").firstOrNull { it.parameterCount >= 2 }
        ?: fail()
    val finalIconSizeF = splashViewBuilder.field("mFinalIconSize") ?: fail()
    val outerF =
      splashViewBuilder.declaredFields
        .firstOrNull { it.type.name.endsWith("SplashscreenContentDrawer") }
        ?.apply { isAccessible = true }
    val drawerClass =
      classOf("com.android.wm.shell.startingsurface.SplashscreenContentDrawer", param)
    val iconSizeF = drawerClass?.field("mIconSize")
    val noBackgroundScaleF = drawerClass?.field("mNoBackgroundScale")

    createIconDrawable.hookCompat {
      before {
        val state = splashIconState.get()
        splashIconState.remove()

        if ((args[1] as? Boolean) == true) return@before
        val drawable = args[0] as? Drawable ?: return@before
        if (state == null || state.foreground !== drawable) return@before

        args[0] = state.whole
        val outer = outerF?.get(thisObject)
        val size =
          outer?.let { iconSizeF?.getInt(it) }
            ?: run {
              val scale = outer?.let { noBackgroundScaleF?.getFloat(it) } ?: 1.2f
              (finalIconSizeF.getInt(thisObject) / scale).roundToInt()
            }
        finalIconSizeF.set(thisObject, size)
      }
    }
  }

  /**
   * Patch IconColor after it is constructed. Preferred, because it changes nothing else, but it
   * only works while the constructor still exists as a method.
   */
  context(xposed: XposedInterface)
  private fun TryHookScope<Unit>.TryDoScope.hookIconColor(
    param: XposedModuleInterface.PackageReadyParam,
  ) {
    val iconColor =
      classOf(
        $$"com.android.wm.shell.startingsurface.SplashscreenContentDrawer$ColorCache$IconColor",
        param,
      ) ?: fail()
    // Bail out quietly, so the fallback below does not look like an error in the log.
    if (iconColor.declaredConstructors.isEmpty()) fail()
    val mBgColorF = iconColor.field("mBgColor") ?: fail()
    val mIsBgComplexF = iconColor.field("mIsBgComplex") ?: fail()
    iconColor.allConstructors().hookCompat {
      after {
        val mBgColor = mBgColorF.get(thisObject).asType<Int>() ?: return@after
        val mIsBgComplex = mIsBgComplexF.get(thisObject).asType<Boolean>() ?: return@after
        if (!mIsBgComplex && mBgColor == Color.TRANSPARENT) mIsBgComplexF.set(thisObject, true)
      }
    }
    // Deoptimize the caller, not IconColor's constructor.
    deoptimizeSplashCallers(param)
  }

  /**
   * Fallback for builds where R8 inlined IconColor's constructor away, leaving the class with no
   * methods at all to hook.
   *
   * IconColor is built as `new IconColor(hash, fgTester.getDominateColor(),
   * bgTester.getDominateColor(), bgTester.isComplexColor(), ...)`, so mBgColor and mIsBgComplex
   * both come from the same background DrawableColorTester. Forcing that one isComplexColor() call
   * is therefore equivalent to patching the field afterwards, and isComplexColor() has exactly one
   * caller in SplashscreenContentDrawer, so nothing else changes. Unlike the constructor it also
   * survives optimization, being an override of the ColorTester interface.
   */
  context(xposed: XposedInterface)
  private fun TryHookScope<Unit>.TryDoScope.hookBgColorTester(
    param: XposedModuleInterface.PackageReadyParam,
  ) {
    val colorTester =
      classOf(
        $$"com.android.wm.shell.startingsurface.SplashscreenContentDrawer$DrawableColorTester",
        param,
      ) ?: fail()
    // AOSP spells the wrapper getDominateColor(); it can reach us as getDominantColor(), the name
    // the ColorTester interface uses, once the two have been merged.
    val getDominantColorM =
      colorTester.declaredMethods
        .firstOrNull {
          it.parameterCount == 0 && (it.name == "getDominateColor" || it.name == "getDominantColor")
        }
        ?.apply { isAccessible = true } ?: fail()
    colorTester.allMethods("isComplexColor").hookCompat {
      after {
        if (result.asType<Boolean>() != false) return@after
        if (getDominantColorM.invoke(thisObject).asType<Int>() == Color.TRANSPARENT) result = true
      }
    }
    // Deoptimize the caller, not isComplexColor itself.
    deoptimizeSplashCallers(param)
  }

  /**
   * Fallback for R8-optimized builds where DrawableColorTester's wrapper methods are inlined away.
   * The inner ColorTester implementations still override isComplexColor(), and
   * SplashViewBuilder#build() only queries it for the adaptive icon background. Returning true
   * makes the shell draw the whole icon instead of only the foreground, avoiding the 1.2
   * no-background scale and the system icon mask.
   */
  context(xposed: XposedInterface)
  private fun TryHookScope<Unit>.TryDoScope.hookSingleColorTester(
    param: XposedModuleInterface.PackageReadyParam,
  ) {
    val colorTester =
      classOf(
        $$"com.android.wm.shell.startingsurface.SplashscreenContentDrawer$DrawableColorTester$SingleColorTester",
        param,
      ) ?: fail()
    colorTester.allMethods("isComplexColor").hookCompat {
      after { result = true }
    }
    // Deoptimize the caller, not isComplexColor itself.
    deoptimizeSplashCallers(param)
  }

  /**
   * Short methods such as SingleColorTester.isComplexColor() are inlined by ART into their callers.
   * Deoptimizing the callee does not undo that inlining; the callers must be deoptimized instead.
   * In the R8-optimized SystemUI, processAdaptiveIcon() and ColorCache.getIconColor() are inlined
   * into SplashViewBuilder.build(), so build() is the method that actually contains the calls. On
   * builds where they are not inlined, deoptimize them as well if they still exist. Best-effort:
   * missing methods or a failed deoptimize are ignored.
   */
  context(xposed: XposedInterface)
  private fun deoptimizeSplashCallers(param: XposedModuleInterface.PackageReadyParam) {
    classOf(
        $$"com.android.wm.shell.startingsurface.SplashscreenContentDrawer$SplashViewBuilder",
        param,
      )
      ?.method("build")
      ?.deoptimize()
    classOf(
        $$"com.android.wm.shell.startingsurface.SplashscreenContentDrawer$StartingWindowViewBuilder",
        param,
      )
      ?.method("build")
      ?.deoptimize()
    classOf(
        "com.android.wm.shell.startingsurface.SplashscreenContentDrawer",
        param,
      )
      ?.method("processAdaptiveIcon")
      ?.deoptimize()
    classOf(
        $$"com.android.wm.shell.startingsurface.SplashscreenContentDrawer$ColorCache",
        param,
      )
      ?.method("getIconColor")
      ?.deoptimize()
  }

  context(xposed: XposedInterface)
  override fun onHookSettings(param: XposedModuleInterface.PackageReadyParam) {
    // Fix accessibility
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    classOf("com.android.settings.Utils", param)
      ?.allMethods("getAdaptiveIcon")
      ?.deoptimize()
      ?.hookCompat {
        before {
          val icon = args[1].asType<Drawable>() ?: return@before
          args[1] = IconHelper.makeAdaptive(icon)
        }
      }
  }
}
