package be.npmiddenkust.athena.designsystem

import be.npmiddenkust.athena.designsystem.resources.Res
import be.npmiddenkust.athena.designsystem.resources.ic_arrow_back
import be.npmiddenkust.athena.designsystem.resources.ic_bird_hide
import be.npmiddenkust.athena.designsystem.resources.ic_dropdown_arrow
import be.npmiddenkust.athena.designsystem.resources.ic_home
import be.npmiddenkust.athena.designsystem.resources.ic_menu_directions
import be.npmiddenkust.athena.designsystem.resources.ic_mic_voice
import be.npmiddenkust.athena.designsystem.resources.ic_protocol_pdf
import be.npmiddenkust.athena.designsystem.resources.ic_radioactive_warning
import be.npmiddenkust.athena.designsystem.resources.ic_round_status_missing
import be.npmiddenkust.athena.designsystem.resources.ic_round_status_ok
import be.npmiddenkust.athena.designsystem.resources.ic_settings
import be.npmiddenkust.athena.designsystem.resources.ic_sync
import be.npmiddenkust.athena.designsystem.resources.ic_welcome_info
import be.npmiddenkust.athena.designsystem.resources.ic_whats_new
import be.npmiddenkust.athena.designsystem.resources.smartphone_gps_calibratie
import be.npmiddenkust.athena.designsystem.resources.steenuil
import org.jetbrains.compose.resources.DrawableResource

/**
 * Gedeelde Compose Multiplatform iconen voor zowel Android als iOS.
 */
object GlassIcons {
    val ArrowBack: DrawableResource get() = Res.drawable.ic_arrow_back
    val DropdownArrow: DrawableResource get() = Res.drawable.ic_dropdown_arrow
    val Home: DrawableResource get() = Res.drawable.ic_home
    val MenuDirections: DrawableResource get() = Res.drawable.ic_menu_directions
    val MicVoice: DrawableResource get() = Res.drawable.ic_mic_voice
    val Settings: DrawableResource get() = Res.drawable.ic_settings
    val Sync: DrawableResource get() = Res.drawable.ic_sync
    val WelcomeInfo: DrawableResource get() = Res.drawable.ic_welcome_info
    val WhatsNew: DrawableResource get() = Res.drawable.ic_whats_new
    val ProtocolPdf: DrawableResource get() = Res.drawable.ic_protocol_pdf
    val RadioactiveWarning: DrawableResource get() = Res.drawable.ic_radioactive_warning
    val RoundStatusOk: DrawableResource get() = Res.drawable.ic_round_status_ok
    val RoundStatusMissing: DrawableResource get() = Res.drawable.ic_round_status_missing
}

/**
 * Gedeelde achtergrondafbeeldingen (WebP) voor zowel Android als iOS.
 */
object GlassBackdrops {
    val Steenuil: DrawableResource get() = Res.drawable.steenuil
    val BirdHide: DrawableResource get() = Res.drawable.ic_bird_hide
    val SmartphoneGpsCalibration: DrawableResource get() = Res.drawable.smartphone_gps_calibratie
}
