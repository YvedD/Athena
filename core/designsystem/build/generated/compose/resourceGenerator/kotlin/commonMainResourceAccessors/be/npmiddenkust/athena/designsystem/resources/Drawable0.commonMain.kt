@file:OptIn(InternalResourceApi::class)

package be.npmiddenkust.athena.designsystem.resources

import kotlin.OptIn
import kotlin.String
import kotlin.collections.MutableMap
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.InternalResourceApi
import org.jetbrains.compose.resources.ResourceContentHash
import org.jetbrains.compose.resources.ResourceItem

private const val MD: String = "composeResources/be.npmiddenkust.athena.designsystem.resources/"

@delegate:ResourceContentHash(1_441_584_948)
public val Res.drawable.ic_arrow_back: DrawableResource by lazy {
      DrawableResource("drawable:ic_arrow_back", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_arrow_back.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(70_279_290)
public val Res.drawable.ic_bird_hide: DrawableResource by lazy {
      DrawableResource("drawable:ic_bird_hide", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_bird_hide.webp", -1, -1),
      ))
    }

@delegate:ResourceContentHash(369_434_596)
public val Res.drawable.ic_dropdown_arrow: DrawableResource by lazy {
      DrawableResource("drawable:ic_dropdown_arrow", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_dropdown_arrow.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(-1_635_702_683)
public val Res.drawable.ic_home: DrawableResource by lazy {
      DrawableResource("drawable:ic_home", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_home.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(1_198_846_592)
public val Res.drawable.ic_menu_directions: DrawableResource by lazy {
      DrawableResource("drawable:ic_menu_directions", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_menu_directions.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(-341_927_816)
public val Res.drawable.ic_mic_voice: DrawableResource by lazy {
      DrawableResource("drawable:ic_mic_voice", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_mic_voice.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(-1_770_410_843)
public val Res.drawable.ic_protocol_pdf: DrawableResource by lazy {
      DrawableResource("drawable:ic_protocol_pdf", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_protocol_pdf.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(-11_204_649)
public val Res.drawable.ic_radioactive_warning: DrawableResource by lazy {
      DrawableResource("drawable:ic_radioactive_warning", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_radioactive_warning.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(-165_706_148)
public val Res.drawable.ic_round_status_missing: DrawableResource by lazy {
      DrawableResource("drawable:ic_round_status_missing", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_round_status_missing.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(935_855_815)
public val Res.drawable.ic_round_status_ok: DrawableResource by lazy {
      DrawableResource("drawable:ic_round_status_ok", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_round_status_ok.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(1_074_665_198)
public val Res.drawable.ic_settings: DrawableResource by lazy {
      DrawableResource("drawable:ic_settings", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_settings.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(-1_971_983_055)
public val Res.drawable.ic_sync: DrawableResource by lazy {
      DrawableResource("drawable:ic_sync", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_sync.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(878_526_706)
public val Res.drawable.ic_welcome_info: DrawableResource by lazy {
      DrawableResource("drawable:ic_welcome_info", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_welcome_info.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(231_300_953)
public val Res.drawable.ic_whats_new: DrawableResource by lazy {
      DrawableResource("drawable:ic_whats_new", setOf(
        ResourceItem(setOf(), "${MD}drawable/ic_whats_new.xml", -1, -1),
      ))
    }

@delegate:ResourceContentHash(55_795_243)
public val Res.drawable.smartphone_gps_calibratie: DrawableResource by lazy {
      DrawableResource("drawable:smartphone_gps_calibratie", setOf(
        ResourceItem(setOf(), "${MD}drawable/smartphone_gps_calibratie.webp", -1, -1),
      ))
    }

@delegate:ResourceContentHash(1_957_186_887)
public val Res.drawable.steenuil: DrawableResource by lazy {
      DrawableResource("drawable:steenuil", setOf(
        ResourceItem(setOf(), "${MD}drawable/steenuil.webp", -1, -1),
      ))
    }

@InternalResourceApi
internal fun _collectCommonMainDrawable0Resources(map: MutableMap<String, DrawableResource>) {
  map.put("ic_arrow_back", Res.drawable.ic_arrow_back)
  map.put("ic_bird_hide", Res.drawable.ic_bird_hide)
  map.put("ic_dropdown_arrow", Res.drawable.ic_dropdown_arrow)
  map.put("ic_home", Res.drawable.ic_home)
  map.put("ic_menu_directions", Res.drawable.ic_menu_directions)
  map.put("ic_mic_voice", Res.drawable.ic_mic_voice)
  map.put("ic_protocol_pdf", Res.drawable.ic_protocol_pdf)
  map.put("ic_radioactive_warning", Res.drawable.ic_radioactive_warning)
  map.put("ic_round_status_missing", Res.drawable.ic_round_status_missing)
  map.put("ic_round_status_ok", Res.drawable.ic_round_status_ok)
  map.put("ic_settings", Res.drawable.ic_settings)
  map.put("ic_sync", Res.drawable.ic_sync)
  map.put("ic_welcome_info", Res.drawable.ic_welcome_info)
  map.put("ic_whats_new", Res.drawable.ic_whats_new)
  map.put("smartphone_gps_calibratie", Res.drawable.smartphone_gps_calibratie)
  map.put("steenuil", Res.drawable.steenuil)
}
