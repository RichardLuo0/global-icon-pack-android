package com.richardluo.globalIconPack.ui.model

import android.annotation.SuppressLint
import android.app.Application
import android.content.ComponentName
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.os.Parcel
import android.os.Parcelable
import com.richardluo.globalIconPack.MyApplication
import com.richardluo.globalIconPack.iconPack.model.FallbackSettings
import com.richardluo.globalIconPack.iconPack.model.IconEntry
import com.richardluo.globalIconPack.iconPack.model.IconFallback
import com.richardluo.globalIconPack.iconPack.model.IconPackConfig
import com.richardluo.globalIconPack.iconPack.model.NormalIconEntry
import com.richardluo.globalIconPack.iconPack.model.defaultIconPackConfig
import com.richardluo.globalIconPack.iconPack.model.withConfig
import com.richardluo.globalIconPack.iconPack.source.getComponentName
import com.richardluo.globalIconPack.iconPack.source.loadIconPack
import com.richardluo.globalIconPack.ui.viewModel.createIconPackCacheWithThemeAware
import com.richardluo.globalIconPack.utils.AXMLEditor
import com.richardluo.globalIconPack.utils.IconHelper
import com.richardluo.globalIconPack.utils.IconPackCreator.ApkBuilder
import com.richardluo.globalIconPack.utils.Logger.logD
import com.richardluo.globalIconPack.utils.Logger.logE
import com.richardluo.globalIconPack.utils.SingletonManager.get
import com.richardluo.globalIconPack.utils.ThemeColorMonitor
import com.richardluo.globalIconPack.utils.get
import com.richardluo.globalIconPack.utils.isHighByte
import com.richardluo.globalIconPack.utils.parseXML
import com.richardluo.globalIconPack.utils.resettableLazy
import java.util.concurrent.ConcurrentHashMap
import kotlin.getValue
import kotlinx.parcelize.Parceler
import kotlinx.parcelize.Parcelize
import org.xmlpull.v1.XmlPullParser

private class IconEntryWithId(val entry: IconEntry, val id: Int) : IconEntry by entry

@Parcelize
class IconPack(val context: Application, val pack: String) : Parcelable {
  var res = context.packageManager.getResourcesForApplication(pack)
  val info by lazy { loadIconPack(res, pack) }
  val iconFallbackLazy = resettableLazy {
    IconFallback(FallbackSettings(info), ::getIcon, defaultIconPackConfig).orNullIfEmpty()
  }
  val iconFallback by iconFallbackLazy

  val iconEntryMap by lazy { info.iconEntryMap }

  private val idCache = ConcurrentHashMap<String, Int>()

  private val themeColorMonitor = ThemeColorMonitor(context)

  fun updateResources() {
    themeColorMonitor.update {
      res = context.packageManager.getResourcesForApplication(pack)
      iconFallbackLazy.reset()
      logD("resources updated")
    }
  }

  fun getIconEntry(cn: ComponentName, iconPackAsFallback: Boolean = false) =
    (iconEntryMap[cn]
        ?: if (iconPackAsFallback) iconEntryMap[getComponentName(cn.packageName)] else null)
      ?.let { entry -> makeValidEntry(entry) }

  fun makeValidEntry(entry: IconEntry, expectId: Int? = null): IconEntry? {
    // Get id now because it will be used anyway
    // Exclude those without valid drawable id
    val id =
      when (entry.type) {
        IconEntry.Type.Normal,
        IconEntry.Type.Clock -> getDrawableId(entry.name).takeIf { it != 0 } ?: return null
        else -> 0
      }
    return if (expectId == null || id == expectId) {
      id.takeIf { it != 0 }?.let { IconEntryWithId(entry, it) } ?: entry
    } else null
  }

  fun getIcon(entry: IconEntry, iconDpi: Int) =
    when (entry) {
      is IconEntryWithId -> entry.getIcon { res.getDrawableForDensity(entry.id, iconDpi, null) }
      else -> entry.getIcon { getIcon(it, iconDpi) }
    }?.let { IconHelper.makeAdaptive(it) }

  fun getIcon(name: String, iconDpi: Int = 0) =
    getDrawableId(name).takeIf { it != 0 }?.let { res.getDrawableForDensity(it, iconDpi, null) }

  @SuppressLint("DiscouragedApi")
  fun getDrawableId(name: String) =
    idCache.getOrPut(name) { res.getIdentifier(name, "drawable", pack) }

  /**
   * Cache the ids of all drawables at once. getIdentifier() searches all the names of the pack on
   * every call, which adds up to minutes for a pack with tens of thousands of icons.
   */
  fun preloadDrawableIds() {
    val anyId =
      iconEntryMap.values
        .asSequence()
        .filter { it.type != IconEntry.Type.Calendar }
        .take(100)
        .firstNotNullOfOrNull { entry -> getDrawableId(entry.name).takeIf { it != 0 } } ?: return
    // 0xPPTTEEEE, the entries of a type are numbered from 0
    val typeId = anyId and 0xffff0000.toInt()
    var misses = 0
    for (entryId in 0..0xffff) {
      val id = typeId or entryId
      try {
        idCache.putIfAbsent(res.getResourceEntryName(id), id)
        misses = 0
      } catch (_: Resources.NotFoundException) {
        // Can be a gap. Anything missed here is still found by getIdentifier().
        if (++misses > 100) break
      }
    }
  }

  val drawables: Set<IconEntry> by lazy {
    val parser = parseXML(res, "drawable", pack) ?: return@lazy setOf()
    buildSet {
      try {
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
          if (parser.eventType != XmlPullParser.START_TAG) continue
          when (parser.name) {
            "item" -> {
              val drawableName = parser["drawable"] ?: continue
              add(info.clockIconEntryMap[drawableName] ?: NormalIconEntry(drawableName))
            }
          }
        }
      } catch (e: Exception) {
        // Keep what has been parsed, same as loadIconPack()
        logE(e)
      }
    }
  }

  fun copyIcon(
    entry: IconEntry,
    component: String,
    name: String,
    idMap: MutableMap<Int, Int>,
    apkBuilder: ApkBuilder,
  ) =
    entry.copyTo(component, name, apkBuilder::addAppfilter) { resName, newName ->
      copyDrawable(getDrawableId(resName), newName, idMap, apkBuilder)
    }

  private fun copyDrawable(
    resId: Int,
    name: String,
    idMap: MutableMap<Int, Int>,
    apkBuilder: ApkBuilder,
  ): Int {
    if (resId == 0) return 0
    val stream = res.openRawResource(resId)
    return (if (AXMLEditor.isAXML(stream)) {
        val editor = AXMLEditor(stream)
        var i = 0
        editor.replaceResourceId { id ->
          if (!id.isHighByte(0x7f000000)) return@replaceResourceId null
          when (res.getResourceTypeName(id)) {
            "drawable",
            "mipmap" -> idMap.getOrPut(id) { copyDrawable(id, "${name}_${i++}", idMap, apkBuilder) }
            "color" -> apkBuilder.addColor(res.getColor(id, null))
            // getDimension() returns pixels, but it is written as dp
            "dimen" ->
              apkBuilder.addDimen(res.getDimension(id) / res.displayMetrics.density)
            else -> null
          }
        }
        apkBuilder.addDrawable(editor.toStream(), name, ".compiledXML")
      } else apkBuilder.addDrawable(stream, name))
      .also { idMap[resId] = it }
  }

  fun copyFallbacks(name: String, idMap: MutableMap<Int, Int>, apkBuilder: ApkBuilder) {
    info.apply {
      copyFallback(iconBacks, "iconback", "${name}_0", idMap, apkBuilder)
      copyFallback(iconUpons, "iconupon", "${name}_1", idMap, apkBuilder)
      copyFallback(iconMasks, "iconmask", "${name}_2", idMap, apkBuilder)
      apkBuilder.addAppfilter("<scale factor=\"$iconScale\" />")
    }
  }

  private fun copyFallback(
    imgNameList: List<String>,
    tag: String,
    name: String,
    idMap: MutableMap<Int, Int>,
    apkBuilder: ApkBuilder,
  ) {
    if (imgNameList.isEmpty()) return
    val xml = StringBuilder("<$tag")
    imgNameList.forEachIndexed { i, imgName ->
      val newName = "${name}_$i"
      xml.append(" img$i=\"$newName\" ")
      copyDrawable(getDrawableId(imgName), newName, idMap, apkBuilder)
    }
    xml.append("/>")
    apkBuilder.addAppfilter(xml.toString())
  }

  override fun equals(other: Any?) = other is IconPack && other.pack == pack

  override fun hashCode() = pack.hashCode()

  companion object : Parceler<IconPack> {
    fun genIconFrom(
      res: Resources,
      baseIcon: Drawable,
      iconFallback: IconFallback?,
      config: IconPackConfig,
    ) =
      com.richardluo.globalIconPack.iconPack.source.genIconFrom(
        res,
        baseIcon,
        iconFallback.withConfig(config)?.orNullIfEmpty(),
      )

    private val iconPackCache by get { createIconPackCacheWithThemeAware(MyApplication.context) }

    override fun IconPack.write(parcel: Parcel, flags: Int) {
      parcel.writeString(pack)
    }

    override fun create(parcel: Parcel) = iconPackCache[parcel.readString()!!]
  }
}
