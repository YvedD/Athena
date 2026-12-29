package be.npmiddenkust.athena.platform

/**
 * Platformcontroller voor een gecontroleerde harde reset die test- en veldwerkdata opruimt,
 * maar persoonsgegevens, thuislocatie, permissies, app-updategegevens en offline kaarten bewaart.
 */
interface HardResetController {
    fun isProtocolActive(): Boolean
    suspend fun performHardReset(): Boolean
    fun restartApp()
}
