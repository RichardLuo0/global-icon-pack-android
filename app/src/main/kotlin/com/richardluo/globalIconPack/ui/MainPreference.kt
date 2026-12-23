package com.richardluo.globalIconPack.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Help
import androidx.compose.material.icons.automirrored.outlined.Shortcut
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Backpack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.CropOriginal
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.KeyOff
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.ModeNight
import androidx.compose.material.icons.outlined.PhotoSizeSelectSmall
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.ShapeLine
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import androidx.core.graphics.toColorInt
import com.richardluo.globalIconPack.MODE_LOCAL
import com.richardluo.globalIconPack.MODE_PROVIDER
import com.richardluo.globalIconPack.MODE_SHARE
import com.richardluo.globalIconPack.Pref
import com.richardluo.globalIconPack.R
import com.richardluo.globalIconPack.get
import com.richardluo.globalIconPack.ui.components.ClearIconButton
import com.richardluo.globalIconPack.ui.components.IconButtonStyle
import com.richardluo.globalIconPack.ui.components.IconButtonWithTooltip
import com.richardluo.globalIconPack.ui.components.IconPackItem
import com.richardluo.globalIconPack.ui.components.ListItem
import com.richardluo.globalIconPack.ui.components.ListItemPos
import com.richardluo.globalIconPack.ui.components.OneLineText
import com.richardluo.globalIconPack.ui.components.ProvideMyPreferenceTheme
import com.richardluo.globalIconPack.ui.components.SampleTheme
import com.richardluo.globalIconPack.ui.components.TextFieldDialog
import com.richardluo.globalIconPack.ui.components.TextFieldDialogContent
import com.richardluo.globalIconPack.ui.components.TwoLineText
import com.richardluo.globalIconPack.ui.components.animatedShape
import com.richardluo.globalIconPack.ui.components.dialogPreference
import com.richardluo.globalIconPack.ui.components.listBottomItemShape
import com.richardluo.globalIconPack.ui.components.listItemPadding
import com.richardluo.globalIconPack.ui.components.listMiddleItemShape
import com.richardluo.globalIconPack.ui.components.listSingleItemShape
import com.richardluo.globalIconPack.ui.components.listTopItemShape
import com.richardluo.globalIconPack.ui.components.mapListPreference
import com.richardluo.globalIconPack.ui.components.myListPreference
import com.richardluo.globalIconPack.ui.components.myPreference
import com.richardluo.globalIconPack.ui.components.mySliderPreference
import com.richardluo.globalIconPack.ui.components.mySwitchPreference
import com.richardluo.globalIconPack.ui.components.toShape
import com.richardluo.globalIconPack.ui.repo.IconPackApps
import com.richardluo.globalIconPack.utils.DrawablePainter
import com.richardluo.globalIconPack.utils.PathDrawable
import com.richardluo.globalIconPack.utils.isAppGrantedRoot
import com.richardluo.globalIconPack.utils.runCatchingToastOnMain
import java.util.Locale
import me.zhanghai.compose.preference.LocalPreferenceTheme
import me.zhanghai.compose.preference.Preference
import me.zhanghai.compose.preference.ProvidePreferenceLocals

object MainPreference {

  @Composable
  private fun Modifier.topPreference(interactionSource: InteractionSource) =
    padding(listItemPadding)
      .animatedShape(listTopItemShape, interactionSource)
      .background(MaterialTheme.colorScheme.surfaceContainerLow)

  @Composable
  private fun Modifier.middlePreference(interactionSource: InteractionSource) =
    padding(listItemPadding)
      .animatedShape(listMiddleItemShape, interactionSource)
      .background(MaterialTheme.colorScheme.surfaceContainerLow)

  @Composable
  private fun Modifier.bottomPreference(interactionSource: InteractionSource) =
    padding(listItemPadding)
      .animatedShape(listBottomItemShape, interactionSource)
      .background(MaterialTheme.colorScheme.surfaceContainerLow)

  @Composable
  private fun Modifier.singlePreference(interactionSource: InteractionSource) =
    padding(listItemPadding)
      .animatedShape(listSingleItemShape, interactionSource)
      .background(MaterialTheme.colorScheme.surfaceContainerLow)

  @Composable
  fun General(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val context = LocalContext.current

    LazyColumn(modifier = modifier, contentPadding = contentPadding) {
      item(key = "rootStatus", contentType = "RootStatusPreference") {
        var rooted by remember { mutableStateOf(isAppGrantedRoot()) }
        val interactionSource = remember { MutableInteractionSource() }

        fun refreshRoot() {
          rooted = isAppGrantedRoot()
        }

        Crossfade(rooted) {
          if (it)
            Preference(
              title = {
                CompositionLocalProvider(
                  LocalContentColor provides MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                  TwoLineText(stringResource(R.string.general_rootStatus))
                }
              },
              modifier =
                Modifier.singlePreference(interactionSource)
                  .background(MaterialTheme.colorScheme.primaryContainer)
                  .clickable(interactionSource, ripple(), onClick = ::refreshRoot),
              enabled = true,
              icon = {
                Icon(
                  Icons.Outlined.Key,
                  "rootStatus",
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              },
              summary = {
                CompositionLocalProvider(
                  LocalContentColor provides MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                  TwoLineText(stringResource(R.string.general_rootStatus_rooted))
                }
              },
            )
          else
            Preference(
              title = {
                CompositionLocalProvider(
                  LocalContentColor provides MaterialTheme.colorScheme.onErrorContainer
                ) {
                  TwoLineText(stringResource(R.string.general_rootStatus))
                }
              },
              modifier =
                Modifier.singlePreference(interactionSource)
                  .background(MaterialTheme.colorScheme.errorContainer)
                  .clickable(interactionSource, ripple(), onClick = ::refreshRoot),
              enabled = true,
              icon = {
                Icon(
                  Icons.Outlined.KeyOff,
                  "rootStatus",
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                )
              },
              summary = {
                CompositionLocalProvider(
                  LocalContentColor provides MaterialTheme.colorScheme.onErrorContainer
                ) {
                  TwoLineText(stringResource(R.string.general_rootStatus_notRooted))
                }
              },
            )
        }
      }
      spacer()
      myListPreference(
        modifier = { Modifier.topPreference(it) },
        icon = { AnimatedContent(it) { Icon(modeToIcon(it), it) } },
        key = Pref.MODE.key,
        defaultValue = Pref.MODE.def,
        values = listOf(MODE_SHARE, MODE_PROVIDER, MODE_LOCAL),
        title = { TwoLineText(modeToTitle(context, it)) },
        summary = { TwoLineText(modeToSummary(context, it)) },
      ) { pos, value, currentValue, onClick ->
        ModeItem(pos, value, value == currentValue, onClick)
      }
      mapListPreference(
        modifier = { Modifier.middlePreference(it) },
        icon = { Icon(Icons.Outlined.Backpack, Pref.ICON_PACK.key) },
        key = Pref.ICON_PACK.key,
        defaultValue = Pref.ICON_PACK.def,
        getValueMap = { IconPackApps.flow.collectAsState(null).value },
        title = { TwoLineText(stringResource(R.string.general_iconPack)) },
        summary = { key, value ->
          Text(
            value?.label
              ?: key.takeIf { it.isNotEmpty() }
              ?: stringResource(R.string.general_iconPack_summary)
          )
        },
      ) { pos, key, value, currentKey, onClick ->
        IconPackItem(key, value, key == currentKey, pos.toShape(), onClick)
      }
      mySwitchPreference(
        modifier = { Modifier.middlePreference(it) },
        icon = {},
        key = Pref.ICON_PACK_AS_FALLBACK.key,
        defaultValue = Pref.ICON_PACK_AS_FALLBACK.def,
        title = { TwoLineText(stringResource(R.string.general_iconPackAsFallback)) },
        summary = { TwoLineText(stringResource(R.string.general_iconPackAsFallback_summary)) },
      )
      mySwitchPreference(
        modifier = { Modifier.middlePreference(it) },
        icon = { Icon(Icons.AutoMirrored.Outlined.Shortcut, Pref.SHORTCUT.key) },
        key = Pref.SHORTCUT.key,
        defaultValue = Pref.SHORTCUT.def,
        title = { TwoLineText(stringResource(R.string.general_shortcut)) },
      )
      mySwitchPreference(
        modifier = { Modifier.middlePreference(it) },
        icon = { Icon(Icons.Outlined.Contrast, Pref.FORCE_MONOCHROME.key) },
        key = Pref.FORCE_MONOCHROME.key,
        defaultValue = Pref.FORCE_MONOCHROME.def,
        title = { TwoLineText(stringResource(R.string.general_forceMonochrome)) },
      )
      myPreference(
        modifier = { Modifier.bottomPreference(it) },
        icon = { Icon(Icons.Outlined.Merge, "openMerger") },
        key = "openMerger",
        onClick = { context.startActivity(Intent(context, IconPackMergerActivity::class.java)) },
        title = { TwoLineText(stringResource(R.string.general_mergeIconPack)) },
        summary = { TwoLineText(stringResource(R.string.general_mergeIconPack_summary)) },
      )
    }
  }

  @Composable
  fun IconPack(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val context = LocalContext.current

    LazyColumn(modifier = modifier, contentPadding = contentPadding) {
      myPreference(
        modifier = { Modifier.singlePreference(it) },
        icon = { Icon(Icons.Outlined.Edit, "iconVariant") },
        key = "iconVariant",
        enabled = { it.get(Pref.MODE) != MODE_LOCAL && it.get(Pref.ICON_PACK).isNotEmpty() },
        onClick = { context.startActivity(Intent(context, IconVariantActivity::class.java)) },
        title = { TwoLineText(stringResource(R.string.iconPack_iconVariant)) },
        summary = { TwoLineText(stringResource(R.string.iconPack_iconVariant_summary)) },
      )
      spacer()
      fallbackPref(context)
    }
  }

  private class Mask(val name: String, val pathData: String)

  private val masks =
    listOf(
      Mask("Original", ""),
      Mask("Circle", "M50 0a50 50 0 1 1 0 100A50 50 0 1 1 50 0"),
      Mask("Rectangle", "M0 0h100V100H0V0"),
      Mask("Round rect", "M20 0S0 0 0 20V80s0 20 20 20H80s20 0 20-20V20S100 0 80 0H20"),
      Mask(
        "Superellipse",
        "M100 50l-.005-1.569-.016-1.227-.025-1.123-.036-1.061-.046-1.016-.057-.981-.067-.953-.077-.928-.087-.908-.098-.89-.107-.872-.118-.857-.128-.843-.139-.83-.148-.817-.159-.805-.168-.794-.179-.783-.189-.772-.199-.762-.209-.752-.219-.743-.229-.733-.239-.723-.248-.714-.259-.705-.269-.696-.278-.688-.288-.678-.299-.67-.307-.66-.318-.653-.327-.643-.337-.635-.346-.626-.356-.617-.366-.609-.375-.6-.384-.592-.394-.583-.403-.574-.413-.566-.421-.556-.432-.548-.44-.54-.449-.53-.459-.521-.468-.513-.477-.504-.485-.495-.495-.485-.504-.477-.513-.468-.521-.459-.53-.449-.54-.44-.548-.432-.556-.421-.566-.413-.574-.403-.583-.394-.592-.384-.6-.375-.609-.366-.617-.356-.626-.346-.635-.337-.643-.327-.653-.318-.66-.307-.67-.299-.678-.288-.688-.278-.696-.269-.705-.259-.714-.248-.723-.239-.733-.229-.743-.219-.752-.209-.762-.199-.772-.189-.783-.179-.794-.168-.805-.159-.817-.148-.83-.139-.843-.128-.857-.118-.872-.107-.89-.098-.908-.087L57.93.252 56.977.185 55.996.128 54.98.082 53.919.046 52.796.021 51.569.005 50 0 48.431.005 47.204.021 46.081.046 45.02.082 44.004.128l-.981.057-.953.067-.928.077-.908.087-.89.098-.872.107-.857.118-.843.128-.83.139-.817.148-.805.159-.794.168-.783.179-.772.189-.762.199-.752.209-.743.219-.733.229-.723.239-.714.248-.705.259-.696.269-.688.278-.678.288-.67.299-.66.307-.653.318-.643.327-.635.337-.626.346-.617.356-.609.366-.6.375-.592.384-.583.394-.574.403-.566.413-.556.421-.548.432-.54.44-.53.449-.521.459-.513.468-.504.477-.495.485-.485.495-.477.504-.468.513-.459.521-.449.53-.44.54-.432.548-.421.556-.413.566-.403.574-.394.583-.384.592-.375.6-.366.609-.356.617-.346.626-.337.635-.327.643-.318.653-.307.66-.299.67-.288.678-.278.688-.269.696-.259.705-.248.714-.239.723-.229.733-.219.743-.209.752-.199.762-.189.772-.179.783-.168.794-.159.805-.148.817-.139.83-.128.843-.118.857-.107.872-.098.89-.087.908-.077.928-.067.953-.057.981L.082 45.02.046 46.081.021 47.204.005 48.431 0 50 .005 51.569.021 52.796.046 53.919.082 54.98.128 55.996l.057.981.067.953.077.928.087.908.098.89.107.872.118.857.128.843.139.83.148.817.159.805.168.794.179.783.189.772.199.762.209.752.219.743.229.733.239.723.248.714.259.705.269.696.278.688.288.678.299.67.307.66.318.653.327.643.337.635.346.626.356.617.366.609.375.6.384.592.394.583.403.574.413.566.421.556.432.548.44.54.449.53.459.521.468.513.477.504.485.495.495.485.504.477.513.468.521.459.53.449.54.44.548.432.556.421.566.413.574.403.583.394.592.384.6.375.609.366.617.356.626.346.635.337.643.327.653.318.66.307.67.299.678.288.688.278.696.269.705.259.714.248.723.239.733.229.743.219.752.209.762.199.772.189.783.179.794.168.805.159.817.148.83.139.843.128.857.118.872.107.89.098.908.087.928.077.953.067.981.057 1.016.046 1.061.036 1.123.025 1.227.016L50 100l1.569-.005 1.227-.016 1.123-.025 1.061-.036 1.016-.046.981-.057.953-.067.928-.077.908-.087.89-.098.872-.107.857-.118.843-.128.83-.139.817-.148.805-.159.794-.168.783-.179.772-.189.762-.199.752-.209.743-.219.733-.229.723-.239.714-.248.705-.259.696-.269.688-.278.678-.288.67-.299.66-.307.653-.318.643-.327.635-.337.626-.346.617-.356.609-.366.6-.375.592-.384.583-.394.574-.403.566-.413.556-.421.548-.432.54-.44.53-.449.521-.459.513-.468.504-.477.495-.485.485-.495.477-.504.468-.513.459-.521.449-.53.44-.54.432-.548.421-.556.413-.566.403-.574.394-.583.384-.592.375-.6.366-.609.356-.617.346-.626.337-.635.327-.643.318-.653.307-.66.299-.67.288-.678.278-.688.269-.696.259-.705.248-.714.239-.723.229-.733.219-.743.209-.752.199-.762.189-.772.179-.783.168-.794.159-.805.148-.817.139-.83.128-.843.118-.857.107-.872.098-.89.087-.908.077-.928.067-.953.057-.981.046-1.016.036-1.061.025-1.123.016-1.227L100 50Z",
      ),
      Mask(
        "Teardrops",
        "M50 0C22.4 0 0 22.4 0 50s22.4 50 50 50H88c6.6 0 12-5.4 12-12V50C100 22.4 77.6 0 50 0Z",
      ),
    )

  @Composable
  fun Fallback(modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState()) {
    val context = LocalContext.current

    LazyColumn(modifier = modifier, state = state) { fallbackPref(context) }
  }

  fun LazyListScope.fallbackPref(context: Context) {
    mySwitchPreference(
      modifier = { Modifier.topPreference(it) },
      icon = { Icon(Icons.Outlined.SettingsBackupRestore, Pref.ICON_FALLBACK.key) },
      key = Pref.ICON_FALLBACK.key,
      defaultValue = Pref.ICON_FALLBACK.def,
      title = { TwoLineText(stringResource(R.string.iconPack_iconFallback)) },
      summary = { TwoLineText(stringResource(R.string.iconPack_iconFallback_summary)) },
    )
    mySwitchPreference(
      modifier = { Modifier.middlePreference(it) },
      icon = {},
      enabled = { it.get(Pref.ICON_FALLBACK) },
      key = Pref.SCALE_ONLY_FOREGROUND.key,
      defaultValue = Pref.SCALE_ONLY_FOREGROUND.def,
      title = { TwoLineText(stringResource(R.string.iconPack_scaleOnlyForeground)) },
    )
    mySwitchPreference(
      modifier = { Modifier.middlePreference(it) },
      icon = {},
      enabled = { it.get(Pref.ICON_FALLBACK) },
      key = Pref.BACK_AS_ADAPTIVE_BACK.key,
      defaultValue = Pref.BACK_AS_ADAPTIVE_BACK.def,
      title = { TwoLineText(stringResource(R.string.iconPack_backAsAdaptiveBack)) },
    )
    mySliderPreference(
      modifier = { Modifier.middlePreference(it) },
      icon = {},
      enabled = { it.get(Pref.ICON_FALLBACK) },
      key = Pref.NON_ADAPTIVE_SCALE.key,
      defaultValue = Pref.NON_ADAPTIVE_SCALE.def,
      valueRange = 0.1f..1.5f,
      valueSteps = 13,
      title = { TwoLineText(stringResource(R.string.iconPack_nonAdaptiveScale)) },
      summary = { OneLineText("%.2f".format(it)) },
      valueToText = { "%.2f".format(Locale.ROOT, it) },
    )
    mySwitchPreference(
      modifier = { Modifier.bottomPreference(it) },
      icon = {},
      enabled = { it.get(Pref.ICON_FALLBACK) },
      key = Pref.CONVERT_TO_ADAPTIVE.key,
      defaultValue = Pref.CONVERT_TO_ADAPTIVE.def,
      title = { TwoLineText(stringResource(R.string.iconPack_convertToAdaptive)) },
      summary = { TwoLineText(stringResource(R.string.iconPack_convertToAdaptive_summary)) },
    )
    spacer()
    mySwitchPreference(
      modifier = { Modifier.topPreference(it) },
      icon = {},
      enabled = { it.get(Pref.ICON_FALLBACK) },
      key = Pref.OVERRIDE_ICON_FALLBACK.key,
      defaultValue = Pref.OVERRIDE_ICON_FALLBACK.def,
      title = { TwoLineText(stringResource(R.string.iconPack_overrideIconFallback)) },
      summary = { TwoLineText(stringResource(R.string.iconPack_overrideIconFallback_summary)) },
    )
    mySliderPreference(
      modifier = { Modifier.middlePreference(it) },
      icon = { Icon(Icons.Outlined.PhotoSizeSelectSmall, Pref.ICON_PACK_SCALE.key) },
      enabled = { it.get(Pref.ICON_FALLBACK) && it.get(Pref.OVERRIDE_ICON_FALLBACK) },
      key = Pref.ICON_PACK_SCALE.key,
      defaultValue = Pref.ICON_PACK_SCALE.def,
      valueRange = 0.1f..1.5f,
      valueSteps = 13,
      title = { TwoLineText(stringResource(R.string.iconPack_iconPackScale)) },
      summary = { OneLineText("%.2f".format(it)) },
      valueToText = { "%.2f".format(Locale.ROOT, it) },
    )
    dialogPreference(
      modifier = { Modifier.middlePreference(it) },
      icon = { Icon(Icons.Outlined.ShapeLine, Pref.ICON_PACK_SHAPE.key) },
      enabled = { it.get(Pref.ICON_FALLBACK) && it.get(Pref.OVERRIDE_ICON_FALLBACK) },
      key = Pref.ICON_PACK_SHAPE.key,
      defaultValue = Pref.ICON_PACK_SHAPE.def,
      title = { TwoLineText(stringResource(R.string.iconPack_iconPackShape)) },
      summary = {
        val iconColor = LocalPreferenceTheme.current.iconColor
        AnimatedContent(it) {
          if (it.isNotEmpty())
            Icon(
              DrawablePainter(PathDrawable(it, iconColor)),
              contentDescription = Pref.ICON_PACK_SHAPE.key,
              modifier = Modifier.size(26.dp).padding(4.dp),
            )
        }
      },
    ) { state, dismiss ->
      val iconColor = LocalPreferenceTheme.current.iconColor

      val openCustomizeDialog = rememberSaveable { mutableStateOf(false) }
      var value by state
      Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        LazyVerticalGrid(
          modifier = Modifier.heightIn(max = 500.dp).padding(vertical = 16.dp),
          columns = GridCells.Adaptive(minSize = 74.dp),
        ) {
          items(masks, key = { it.name }) {
            Column(
              modifier =
                Modifier.clip(MaterialTheme.shapes.medium)
                  .clickable {
                    value = it.pathData
                    dismiss()
                  }
                  .fillMaxWidth()
                  .padding(vertical = 8.dp, horizontal = 4.dp)
            ) {
              if (it.pathData.isNotEmpty())
                Image(
                  remember(it) { DrawablePainter(PathDrawable(it.pathData, iconColor)) },
                  contentDescription = it.name,
                  modifier = Modifier.padding(horizontal = 12.dp).aspectRatio(1f),
                  contentScale = ContentScale.Crop,
                )
              else
                Icon(
                  Icons.Outlined.CropOriginal,
                  contentDescription = it.name,
                  modifier = Modifier.padding(horizontal = 12.dp).aspectRatio(1f),
                  tint = iconColor,
                )
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                it.name,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
        TextButton(onClick = { openCustomizeDialog.value = true }) {
          Text(text = stringResource(R.string.iconPack_iconPackShape_customize))
        }
      }

      TextFieldDialog(
        openCustomizeDialog,
        title = { Text(stringResource(R.string.iconPack_iconPackShape_pathData)) },
        initValue = value,
      ) {
        runCatchingToastOnMain(context) {
          if (PathParser.createPathFromPathData(it.toString()).isEmpty)
            throw Exception("Not a valid path!")
          value = it.toString()
          dismiss()
        }
      }
    }
    dialogPreference(
      modifier = { Modifier.middlePreference(it) },
      icon = { Icon(Icons.Outlined.ColorLens, Pref.ICON_PACK_SHAPE.key) },
      enabled = {
        it.get(Pref.ICON_FALLBACK) &&
          it.get(Pref.OVERRIDE_ICON_FALLBACK) &&
          it.get(Pref.ICON_PACK_SHAPE).isNotEmpty()
      },
      key = Pref.ICON_PACK_SHAPE_COLOR.key,
      defaultValue = Pref.ICON_PACK_SHAPE_COLOR.def,
      title = { TwoLineText(stringResource(R.string.iconPack_iconPackShape_color)) },
      summary = { value ->
        AnimatedContent(Color(value)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier.size(26.dp).padding(4.dp).drawBehind {
                  drawRoundRect(it, cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                }
            )
            OneLineText("#" + value.toHexString())
          }
        }
      },
    ) { state, dismiss ->
      TextFieldDialogContent(
        initValue = state.value.toHexString(),
        prefix = { Text("#") },
        leadingIcon = {
          val color = runCatching { Color("#${it.text}".toColorInt()) }.getOrDefault(Color.White)
          Box(
            modifier =
              Modifier.size(24.dp).drawBehind {
                drawRoundRect(color, cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()))
              }
          )
        },
        trailingIcon = { ClearIconButton(it.text) { it.clearText() } },
        onCancel = dismiss,
      ) {
        runCatchingToastOnMain(context) {
          state.value = "#$it".toColorInt()
          dismiss()
        }
      }
    }
    mySwitchPreference(
      modifier = { Modifier.bottomPreference(it) },
      icon = { Icon(Icons.Outlined.FlipToFront, Pref.ICON_PACK_ENABLE_UPON.key) },
      enabled = { it.get(Pref.ICON_FALLBACK) && it.get(Pref.OVERRIDE_ICON_FALLBACK) },
      key = Pref.ICON_PACK_ENABLE_UPON.key,
      defaultValue = Pref.ICON_PACK_ENABLE_UPON.def,
      title = { TwoLineText(stringResource(R.string.iconPack_iconPackEnableUpon)) },
    )
  }

  @Composable
  fun Pixel(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp)) {
    LazyColumn(modifier = modifier, contentPadding = contentPadding) {
      dialogPreference(
        modifier = { Modifier.topPreference(it) },
        icon = { Icon(Icons.Outlined.Apps, Pref.PIXEL_LAUNCHER_PACKAGE.key) },
        key = Pref.PIXEL_LAUNCHER_PACKAGE.key,
        defaultValue = Pref.PIXEL_LAUNCHER_PACKAGE.def,
        title = { TwoLineText(stringResource(R.string.pixel_pixelLauncherPackage)) },
        summary = {
          TwoLineText(
            if (it == Pref.PIXEL_LAUNCHER_PACKAGE.def)
              stringResource(R.string.pixel_pixelLauncherPackage_summary)
            else it
          )
        },
      ) { state, dismiss ->
        TextFieldDialogContent(
          initValue = state.value,
          lineLimits = TextFieldLineLimits.MultiLine(2),
          onCancel = dismiss,
          trailingIcon = {
            IconButtonWithTooltip(Icons.Outlined.Restore, "Restore", IconButtonStyle.None) {
              it.setTextAndPlaceCursorAtEnd(Pref.PIXEL_LAUNCHER_PACKAGE.def)
            }
          },
        ) {
          state.value = it.toString()
          dismiss()
        }
      }
      mySwitchPreference(
        modifier = { Modifier.bottomPreference(it) },
        icon = {},
        key = Pref.NO_SHADOW.key,
        defaultValue = Pref.NO_SHADOW.def,
        title = { TwoLineText(stringResource(R.string.pixel_noShadow)) },
        summary = { TwoLineText(stringResource(R.string.pixel_noShadow_summary)) },
      )
      spacer()
      mySwitchPreference(
        modifier = { Modifier.topPreference(it) },
        icon = { Icon(Icons.Outlined.CalendarMonth, Pref.FORCE_LOAD_CLOCK_AND_CALENDAR.key) },
        key = Pref.FORCE_LOAD_CLOCK_AND_CALENDAR.key,
        defaultValue = Pref.FORCE_LOAD_CLOCK_AND_CALENDAR.def,
        title = { TwoLineText(stringResource(R.string.pixel_forceLoadClockAndCalendar)) },
      )
      mySwitchPreference(
        modifier = { Modifier.middlePreference(it) },
        icon = {},
        enabled = { it.get(Pref.FORCE_LOAD_CLOCK_AND_CALENDAR) },
        key = Pref.CLOCK_USE_FALLBACK_MASK.key,
        defaultValue = Pref.CLOCK_USE_FALLBACK_MASK.def,
        title = { TwoLineText(stringResource(R.string.pixel_clockUseFallbackMask)) },
      )
      mySwitchPreference(
        modifier = { Modifier.bottomPreference(it) },
        icon = {},
        enabled = { it.get(Pref.FORCE_LOAD_CLOCK_AND_CALENDAR) },
        key = Pref.DISABLE_CLOCK_SECONDS.key,
        defaultValue = Pref.DISABLE_CLOCK_SECONDS.def,
        title = { TwoLineText(stringResource(R.string.pixel_disableClockSeconds)) },
      )
      spacer()
      mySwitchPreference(
        modifier = { Modifier.singlePreference(it) },
        icon = {},
        key = Pref.FORCE_ACTIVITY_ICON_FOR_TASK.key,
        defaultValue = Pref.FORCE_ACTIVITY_ICON_FOR_TASK.def,
        title = { TwoLineText(stringResource(R.string.pixel_forceActivityIconForTask)) },
        summary = { TwoLineText(stringResource(R.string.pixel_forceActivityIconForTask_summary)) },
      )
      spacer()
      mySwitchPreference(
        modifier = { Modifier.singlePreference(it) },
        icon = { Icon(Icons.Outlined.ModeNight, Pref.RELOAD_ICON_ON_THEME_CHANGE.key) },
        key = Pref.RELOAD_ICON_ON_THEME_CHANGE.key,
        defaultValue = Pref.RELOAD_ICON_ON_THEME_CHANGE.def,
        title = { TwoLineText(stringResource(R.string.pixel_reloadIconOnThemeChange)) },
        summary = { TwoLineText(stringResource(R.string.pixel_reloadIconOnThemeChange_summary)) },
      )
    }
  }

  private fun LazyListScope.spacer() {
    item { Spacer(Modifier.height(8.dp)) }
  }

  @Composable
  fun ModeItem(pos: ListItemPos, mode: String, selected: Boolean = false, onClick: () -> Unit) {
    val context = LocalContext.current
    ListItem(
      { Icon(modeToIcon(mode), mode) },
      { Text(modeToTitle(context, mode)) },
      { Text(modeToSummary(context, mode)) },
      selected,
      pos.toShape(),
      onClick = onClick,
    )
  }

  fun modeToIcon(mode: String) =
    when (mode) {
      MODE_SHARE -> Icons.Outlined.Share
      MODE_PROVIDER -> Icons.Outlined.SettingsRemote
      MODE_LOCAL -> Icons.Outlined.Memory
      else -> Icons.AutoMirrored.Outlined.Help
    }

  fun modeToTitle(context: Context, mode: String) =
    when (mode) {
      MODE_SHARE -> context.getString(R.string.general_mode_shareMode)
      MODE_PROVIDER -> context.getString(R.string.general_mode_providerMode)
      MODE_LOCAL -> context.getString(R.string.general_mode_localMode)
      else -> mode
    }

  fun modeToSummary(context: Context, mode: String) =
    when (mode) {
      MODE_SHARE -> context.getString(R.string.general_mode_shareMode_summary)
      MODE_PROVIDER -> context.getString(R.string.general_mode_providerMode_summary)
      MODE_LOCAL -> context.getString(R.string.general_mode_localMode_summary)
      else -> mode
    }
}

@Preview(showBackground = true)
@Composable
private fun GeneralPreview() {
  SampleTheme {
    ProvideMyPreferenceTheme {
      ProvidePreferenceLocals {
        MainPreference.General()
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun IconPackPreview() {
  SampleTheme {
    ProvideMyPreferenceTheme { ProvidePreferenceLocals { MainPreference.IconPack() } }
  }
}

@Preview(showBackground = true)
@Composable
private fun PixelPreview() {
  SampleTheme {
    ProvideMyPreferenceTheme { ProvidePreferenceLocals { MainPreference.Pixel() } }
  }
}
