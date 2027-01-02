package com.richardluo.globalIconPack.xposed

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.Drawable
import com.richardluo.globalIconPack.utils.Logger.logE
import com.richardluo.globalIconPack.utils.Masked
import com.richardluo.globalIconPack.utils.PathDrawable
import com.richardluo.globalIconPack.utils.UnClipAdaptiveIconDrawable
import com.richardluo.globalIconPack.utils.asType
import com.richardluo.globalIconPack.utils.classOf
import com.richardluo.globalIconPack.utils.field
import com.richardluo.globalIconPack.utils.getAs
import com.richardluo.globalIconPack.utils.hook
import com.richardluo.globalIconPack.utils.method
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModuleInterface
import java.lang.reflect.Field
import java.util.WeakHashMap

// Launcher3's DragView takes the background and foreground layers of the adaptive icon and clips
// them with getIconMask(), which is the system icon shape. For our UnClip icons that bypasses the
// icon pack's own mask: CustomDrawable draws the mask itself, but CustomAdaptiveIconDrawable exposes
// the raw base layers and only applies its mask in its own draw(), which DragView never calls.
// Other UnClip drawables are unclipped on the home screen as well, so DragView should not clip them
// either.
class ReplaceDragIconMask : Hook {
  private class DragPlan(
    val oldMaskPath: Path,
    val mask: Drawable?,
    val background: Drawable,
    val foreground: Drawable,
    val badge: Drawable?,
    val translateX: Float,
    val translateY: Float,
    val maskBounds: Rect,
  )

  private class CachedMaskBitmap(val width: Int, val height: Int, val bitmap: Bitmap)

  private class CachedMaskPath(
    val width: Int,
    val height: Int,
    val left: Int,
    val top: Int,
    val path: Path,
  )

  private val maskBitmapCache = WeakHashMap<Drawable, CachedMaskBitmap>()
  private val maskPathCache = WeakHashMap<Drawable, CachedMaskPath>()
  private val maskCacheLock = Any()
  private val maskPaint =
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG or Paint.FILTER_BITMAP_FLAG)
  private val dstOut = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)

  context(xposed: XposedInterface)
  override fun onHookPixelLauncher(param: XposedModuleInterface.PackageReadyParam) {
    val dragViewClass =
      classOf("com.android.launcher3.dragndrop.DragView", param) ?: return
    val drawM = dragViewClass.method("draw", Canvas::class.java) ?: return
    val scaledMaskPathF = dragViewClass.field("mScaledMaskPath") ?: return
    val bgF = dragViewClass.field("mBgSpringDrawable") ?: return
    val fgF = dragViewClass.field("mFgSpringDrawable") ?: return
    val badgeF = dragViewClass.field("mBadge")
    val translateXF = dragViewClass.field("mTranslateX") ?: return
    val translateYF = dragViewClass.field("mTranslateY") ?: return
    val springValueF =
      classOf($$"com.android.launcher3.dragndrop.DragView$SpringFloatValue", param)
        ?.field("mValue")

    drawM.hook {
      val canvas = args.getOrNull(0).asType<Canvas>() ?: return@hook proceed()
      val dragView = thisObject
      val plan =
        runCatching {
            val oldMaskPath =
              scaledMaskPathF.getAs<Path>(dragView) ?: return@runCatching null
            val background =
              bgF.getAs<Drawable>(dragView) ?: return@runCatching null
            val foreground =
              fgF.getAs<Drawable>(dragView) ?: return@runCatching null
            val owner =
              (foreground.callback as? UnClipAdaptiveIconDrawable)
                ?: (background.callback as? UnClipAdaptiveIconDrawable)
                ?: return@runCatching null
            val masked = owner as? Masked
            // CustomAdaptiveIconDrawable without a pack mask falls back to the system mask.
            if (masked != null && masked.mask == null) return@runCatching null
            // Other UnClip icons do not use the system mask on the home screen, so leave their
            // layers unclipped (mask == null) while still letting DragView draw them.
            DragPlan(
              oldMaskPath = oldMaskPath,
              mask = masked?.mask,
              background = background,
              foreground = foreground,
              badge = badgeF?.getAs<Drawable>(dragView),
              translateX = readSpringValue(translateXF.get(dragView), springValueF),
              translateY = readSpringValue(translateYF.get(dragView), springValueF),
              maskBounds = Rect(owner.bounds),
            )
          }
          .onFailure { logE(it) }
          .getOrNull() ?: return@hook proceed()

      // Let the original draw() handle super.draw() and mHasDrawn, but suppress its system mask
      // clipping block; it is drawn manually below.
      scaledMaskPathF.set(dragView, null)
      val result =
        try {
          proceed()
        } finally {
          scaledMaskPathF.set(dragView, plan.oldMaskPath)
        }
      runCatching {
          if (plan.mask != null) drawWithMask(canvas, plan) else drawWithoutMask(canvas, plan)
        }
        .onFailure { logE(it) }
      return@hook result
    }
  }

  private fun readSpringValue(holder: Any?, valueField: Field?): Float {
    holder ?: return 0f
    val field =
      valueField
        ?: runCatching {
            holder.javaClass.getDeclaredField("mValue").apply { isAccessible = true }
          }
          .getOrNull() ?: return 0f
    return field.getFloat(holder)
  }

  private fun drawWithoutMask(canvas: Canvas, plan: DragPlan) {
    val count = canvas.save()
    try {
      plan.background.draw(canvas)
      canvas.save()
      try {
        canvas.translate(plan.translateX, plan.translateY)
        plan.foreground.draw(canvas)
      } finally {
        canvas.restore()
      }
    } finally {
      canvas.restoreToCount(count)
    }
    plan.badge?.draw(canvas)
  }

  private fun drawWithMask(canvas: Canvas, plan: DragPlan) {
    val maskRect = plan.maskBounds
    if (maskRect.isEmpty) {
      drawWithoutMask(canvas, plan)
      return
    }
    val mask = plan.mask!!
    val clipPath = (mask as? PathDrawable)?.let { getMaskPath(it, maskRect) }
    if (clipPath != null) {
      drawWithClipPath(canvas, plan, clipPath)
      return
    }
    drawWithMaskBitmap(canvas, plan, mask, maskRect)
  }

  private fun drawWithClipPath(canvas: Canvas, plan: DragPlan, clipPath: Path) {
    val count = canvas.save()
    try {
      canvas.clipPath(clipPath)
      plan.background.draw(canvas)
      canvas.save()
      try {
        canvas.translate(plan.translateX, plan.translateY)
        plan.foreground.draw(canvas)
      } finally {
        canvas.restore()
      }
    } finally {
      canvas.restoreToCount(count)
    }
    plan.badge?.draw(canvas)
  }

  private fun drawWithMaskBitmap(
    canvas: Canvas,
    plan: DragPlan,
    mask: Drawable,
    maskRect: Rect,
  ) {
    val maskBitmap = getMaskBitmap(mask, maskRect.width(), maskRect.height())
    val layer =
      canvas.saveLayer(
        maskRect.left.toFloat(),
        maskRect.top.toFloat(),
        maskRect.right.toFloat(),
        maskRect.bottom.toFloat(),
        null,
      )
    try {
      canvas.clipRect(maskRect)
      plan.background.draw(canvas)
      canvas.save()
      try {
        canvas.translate(plan.translateX, plan.translateY)
        plan.foreground.draw(canvas)
      } finally {
        canvas.restore()
      }

      maskPaint.xfermode = dstOut
      canvas.drawBitmap(maskBitmap, null, maskRect, maskPaint)
    } finally {
      maskPaint.xfermode = null
      canvas.restoreToCount(layer)
    }
    plan.badge?.draw(canvas)
  }

  private fun getMaskPath(mask: PathDrawable, maskRect: Rect): Path? {
    synchronized(maskCacheLock) {
      maskPathCache[mask]
        ?.takeIf {
          it.width == maskRect.width() &&
            it.height == maskRect.height() &&
            it.left == maskRect.left &&
            it.top == maskRect.top
        }
        ?.let {
          return it.path
        }
      val path = mask.toClipPath(maskRect) ?: return null
      maskPathCache[mask] =
        CachedMaskPath(maskRect.width(), maskRect.height(), maskRect.left, maskRect.top, path)
      return path
    }
  }

  private fun getMaskBitmap(mask: Drawable, width: Int, height: Int): Bitmap {
    synchronized(maskCacheLock) {
      maskBitmapCache[mask]?.takeIf { it.width == width && it.height == height }?.let {
        return it.bitmap
      }
      val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
      val oldBounds = Rect(mask.bounds)
      mask.setBounds(0, 0, width, height)
      try {
        mask.draw(Canvas(bitmap))
      } finally {
        mask.setBounds(oldBounds)
      }
      maskBitmapCache[mask] = CachedMaskBitmap(width, height, bitmap)
      return bitmap
    }
  }
}
