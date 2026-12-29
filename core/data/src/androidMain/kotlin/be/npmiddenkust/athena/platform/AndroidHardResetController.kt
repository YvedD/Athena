package be.npmiddenkust.athena.platform

import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.edit
import androidx.documentfile.provider.DocumentFile
import be.npmiddenkust.athena.NightVisionPreferencesRepository
import be.npmiddenkust.athena.WhatsNewRepository
import be.npmiddenkust.athena.data.AndroidSafFileStorage
import be.npmiddenkust.athena.data.AthenaDatabase
import be.npmiddenkust.athena.data.AthenaPreferencesProvider
import be.npmiddenkust.athena.data.clearAllAthenaTables
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.system.exitProcess

/**
 * Android-implementatie van [HardResetController], 1-op-1 gebaseerd op `AthenaHardResetManager`.
 *
 * Ruimt test- en veldwerkdata, tijdelijke cache en Athena-submappen op (behalve `maps`),
 * maar bewaart persoonsgegevens, thuislocatie, permissies, app-updategegevens en offline kaarten.
 */
class AndroidHardResetController(
    context: Context,
    private val databaseProvider: () -> AthenaDatabase,
    private val isProtocolActiveProvider: () -> Boolean = { false },
    private val preferencesProvider: AthenaPreferencesProvider =
        AthenaPreferencesProvider(context.applicationContext ?: context),
    private val fileStorage: AndroidSafFileStorage =
        AndroidSafFileStorage(context.applicationContext ?: context),
    private val startActivityClassName: String = DEFAULT_START_ACTIVITY_CLASS,
    private val onMapThemeReset: (() -> Unit)? = null
) : HardResetController {

    private val appContext: Context = context.applicationContext ?: context

    override fun isProtocolActive(): Boolean = isProtocolActiveProvider()

    override suspend fun performHardReset(): Boolean = withContext(Dispatchers.IO) {
        if (isProtocolActive()) {
            return@withContext false
        }

        // 1. Room KMP-database volledig leegmaken (waarnemingen, standplaatsen, rondes, coördinator-data)
        runCatching {
            databaseProvider().clearAllAthenaTables()
        }

        // 2. Veldwerk- en projectdataset-voorkeuren wissen (persoonsgegevens, thuislocatie,
        //    SAF-permissies en app-updates blijven bewust behouden)
        appContext.getSharedPreferences(PREFS_SURVEY_STATE, Context.MODE_PRIVATE)
            .edit().clear().commit()
        appContext.getSharedPreferences(PREFS_PROJECT_DATA_JSON, Context.MODE_PRIVATE)
            .edit().clear().commit()
        runCatching {
            preferencesProvider.projectDataMetaDataStore.edit { it.clear() }
        }

        // 3. Kaartthema terugzetten op default 'Dagweergave' (DAY)
        runCatching {
            NightVisionPreferencesRepository(preferencesProvider.nightVisionDataStore)
                .saveSelectedModeName(MAP_THEME_DAY, isRedLight = false)
        }
        runCatching {
            onMapThemeReset?.invoke()
        }

        // 4. 'Wat is nieuw?' resetten zodat het bij volgende start opnieuw getoond wordt
        runCatching {
            WhatsNewRepository(preferencesProvider.whatsNewDataStore).reset()
        }
        appContext.getSharedPreferences(LEGACY_PREFS_WHATS_NEW, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_WHATS_NEW_LAST_DISMISSED_ID)
            .remove(KEY_WHATS_NEW_LAST_SEEN_ID)
            .remove(KEY_LEGACY_HIDE_WELCOME)
            .commit()

        // 5. Tijdelijke cache opruimen, met behoud van offline kaarten ('osmdroid') en 'updates'
        runCatching {
            appContext.cacheDir.listFiles()?.forEach { entry ->
                if (entry.name !in PRESERVED_CACHE_DIRS) {
                    entry.deleteRecursively()
                }
            }
        }

        // 6. Controleer/maak alle noodzakelijke SAF-submappen aan en verwijder oude bestanden
        //    uit alle submappen behalve 'maps' (offline kaarten blijven bewaard)
        runCatching {
            if (fileStorage.hasPersistedAccess()) {
                fileStorage.ensureStructureBlocking()
                fileStorage.subFolders.forEach { folderName ->
                    if (folderName !in PRESERVED_SAF_FOLDERS) {
                        val folder = fileStorage.folder(folderName)
                        if (folder != null) {
                            clearDocumentFolderContents(folder)
                        }
                    }
                }
            }
        }

        // 7. Externe app-cache/bestanden opruimen (behalve eventuele kaarten)
        runCatching {
            appContext.getExternalFilesDir(null)?.listFiles()?.forEach { entry ->
                if (entry.name !in PRESERVED_EXTERNAL_DIRS) {
                    entry.deleteRecursively()
                }
            }
        }

        true
    }

    override fun restartApp() {
        val restartIntent = Intent().apply {
            setClassName(appContext, startActivityClassName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        val resolvedIntent = if (restartIntent.resolveActivity(appContext.packageManager) != null) {
            restartIntent
        } else {
            appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            } ?: restartIntent
        }
        appContext.startActivity(resolvedIntent)
        android.os.Process.killProcess(android.os.Process.myPid())
        exitProcess(0)
    }

    private fun clearDocumentFolderContents(folder: DocumentFile) {
        folder.listFiles().forEach { child ->
            runCatching { child.delete() }
        }
    }

    companion object {
        private const val DEFAULT_START_ACTIVITY_CLASS = "be.npmiddenkust.athena.StartActivity"
        private const val PREFS_SURVEY_STATE = "survey_state"
        private const val PREFS_PROJECT_DATA_JSON = "project_data_json"
        private const val LEGACY_PREFS_WHATS_NEW = "athena_start_ui"
        private const val KEY_WHATS_NEW_LAST_DISMISSED_ID = "whats_new_last_dismissed_id"
        private const val KEY_WHATS_NEW_LAST_SEEN_ID = "whats_new_last_seen_id"
        private const val KEY_LEGACY_HIDE_WELCOME = "hide_welcome_dialog"
        private const val MAP_THEME_DAY = "DAY"

        private val PRESERVED_CACHE_DIRS = setOf(
            "athena_map_tiles",
            "maplibre-cache.db",
            "maplibre-cache.db-wal",
            "maplibre-cache.db-shm",
            "updates",
        )
        private val PRESERVED_SAF_FOLDERS = setOf("maps")
        private val PRESERVED_EXTERNAL_DIRS = setOf("maps")
    }
}
