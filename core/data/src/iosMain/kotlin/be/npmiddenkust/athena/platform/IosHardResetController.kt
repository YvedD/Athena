package be.npmiddenkust.athena.platform

import androidx.datastore.preferences.core.edit
import be.npmiddenkust.athena.NightVisionPreferencesRepository
import be.npmiddenkust.athena.WhatsNewRepository
import be.npmiddenkust.athena.data.AthenaDatabase
import be.npmiddenkust.athena.data.AthenaPreferencesProvider
import be.npmiddenkust.athena.data.IosFileStorage
import be.npmiddenkust.athena.data.clearAllAthenaTables
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * iOS-implementatie van [HardResetController]:
 * - Geblokkeerd zolang een steenuilprotocol actief is.
 * - Leegt alle Room KMP-tabellen (`clearAllAthenaTables`).
 * - Wist veldwerk- en projectdataset-voorkeuren in DataStore (`projectDataMetaDataStore`),
 *   terwijl persoonsgegevens en thuislocatie (`userProfileDataStore`) bewaard blijven.
 * - Reset `WhatsNewRepository` zodat "Wat is nieuw?" opnieuw verschijnt.
 * - Zet het kaartthema terug op Dagweergave (`DAY`).
 * - Ruimt alle submappen van `Documents/Athena` op behalve `maps` (en herstelt ontbrekende submappen),
 *   en ruimt tijdelijke `NSCachesDirectory` op met behoud van offline tegelcaches.
 * - Reset de root Compose-navigatiestate schoon terug naar `Start` via [onResetRootNavigation]
 *   (roept op iOS NOOIT `exitProcess` aan conform Apple App Store Guidelines).
 */
@OptIn(ExperimentalForeignApi::class)
class IosHardResetController(
    private val databaseProvider: () -> AthenaDatabase,
    private val isProtocolActiveProvider: () -> Boolean = { false },
    private val preferencesProvider: AthenaPreferencesProvider = AthenaPreferencesProvider(),
    private val fileStorageAndShare: IosFileStorageAndShare = IosFileStorageAndShare(IosFileStorage()),
    private val onMapThemeReset: (() -> Unit)? = null,
    private val onResetRootNavigation: () -> Unit = {},
) : HardResetController {

    private val fileManager: NSFileManager = NSFileManager.defaultManager

    override fun isProtocolActive(): Boolean = isProtocolActiveProvider()

    override suspend fun performHardReset(): Boolean = withContext(Dispatchers.IO) {
        if (isProtocolActive()) {
            return@withContext false
        }

        // 1. Room KMP-database volledig leegmaken (waarnemingen, standplaatsen, rondes, coördinator-data)
        runCatching {
            databaseProvider().clearAllAthenaTables()
        }

        // 2. Veldwerk- en projectdataset-keys in DataStore wissen (persoonsgegevens blijven bewaard)
        runCatching {
            preferencesProvider.projectDataMetaDataStore.edit { it.clear() }
        }

        // 3. Kaartthema terugzetten naar standaard Dagweergave ('DAY')
        runCatching {
            NightVisionPreferencesRepository(preferencesProvider.nightVisionDataStore)
                .saveSelectedModeName(MAP_THEME_DAY, isRedLight = false)
        }
        runCatching {
            onMapThemeReset?.invoke()
        }

        // 4. 'Wat is nieuw?' resetten zodat het bij volgende start opnieuw verschijnt
        runCatching {
            WhatsNewRepository(preferencesProvider.whatsNewDataStore).reset()
        }

        // 5. Tijdelijke cache in NSCachesDirectory opruimen met behoud van offline tegelcaches
        runCatching {
            val cachesUrl = fileManager.URLForDirectory(
                directory = NSCachesDirectory,
                inDomain = NSUserDomainMask,
                appropriateForURL = null,
                create = false,
                error = null,
            )
            val cachePath = cachesUrl?.path
            if (cachePath != null) {
                val entries = fileManager.contentsOfDirectoryAtPath(cachePath, error = null)
                entries?.forEach { entry ->
                    val name = entry as? String ?: return@forEach
                    if (name !in PRESERVED_CACHE_ENTRIES) {
                        fileManager.removeItemAtPath("$cachePath/$name", error = null)
                    }
                }
            }
        }

        // 6. Alle Documents/Athena-submappen opruimen behalve 'maps' (en ontbrekende submappen herstellen)
        runCatching {
            fileStorageAndShare.clearSubfoldersPreserving(PRESERVED_DOCUMENT_FOLDERS)
        }

        true
    }

    /**
     * Reset op iOS de Compose root-navigatie schoon terug naar `Start` op de main thread.
     * Beëindigt het iOS-proces bewust NOOIT (Apple App Store Guideline 2.5.1).
     */
    override fun restartApp() {
        dispatch_async(dispatch_get_main_queue()) {
            onResetRootNavigation()
        }
    }

    companion object {
        private const val MAP_THEME_DAY = "DAY"
        private val PRESERVED_DOCUMENT_FOLDERS = setOf("maps")
        private val PRESERVED_CACHE_ENTRIES = setOf(
            "athena_map_tiles",
            "maplibre-cache.db",
            "maplibre-cache.db-wal",
            "maplibre-cache.db-shm",
        )
    }
}
