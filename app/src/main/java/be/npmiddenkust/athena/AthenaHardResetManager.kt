package be.npmiddenkust.athena

import android.content.Context
import android.content.Intent
import androidx.documentfile.provider.DocumentFile
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.system.exitProcess

/**
 * Voert een gecontroleerde harde reset uit die test- en veldwerkdata opruimt,
 * maar persoonsgegevens, thuislocatie, permissies, app-updategegevens en offline kaarten bewaart.
 */
object AthenaHardResetManager {

    private val PRESERVED_CACHE_DIRS = setOf("osmdroid", "updates")
    private val PRESERVED_SAF_FOLDERS = setOf("maps")

    fun isProtocolActive(): Boolean {
        return ProtocolSessionController.state.value.phase.isActive
    }

    suspend fun performHardReset(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (isProtocolActive()) {
            return@withContext false
        }

        val appContext = context.applicationContext

        // 1. Room-database volledig leegmaken (waarnemingen, standplaatsen, rondes, coördinator-data)
        runCatching {
            SurveyDatabaseProvider.database(appContext).clearAllTables()
        }

        // 2. Veldwerk- en projectdataset-voorkeuren wissen (persoonsgegevens, thuislocatie,
        //    SAF-permissies en app-updates blijven bewust behouden)
        appContext.getSharedPreferences("survey_state", Context.MODE_PRIVATE)
            .edit().clear().commit()
        appContext.getSharedPreferences("project_data_json", Context.MODE_PRIVATE)
            .edit().clear().commit()

        // 3. Kaartthema terugzetten op default 'Dagweergave'
        NightVisionHelper.setUserSelectedMode(appContext, NightVisionHelper.MapThemeMode.DAY)

        // 4. 'Wat is nieuw?' resetten zodat het bij volgende start opnieuw getoond wordt
        WhatsNewPreferences.reset(appContext)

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
            if (AthenaStorage.hasPersistedAccess(appContext)) {
                AthenaStorage.ensureStructure(appContext)
                AthenaStorage.SUB_FOLDERS.forEach { folderName ->
                    if (folderName !in PRESERVED_SAF_FOLDERS) {
                        val folder = AthenaStorage.folder(appContext, folderName)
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
                if (entry.name != "maps" && entry.name != "osmdroid") {
                    entry.deleteRecursively()
                }
            }
        }

        true
    }

    fun restartApp(context: Context) {
        val appContext = context.applicationContext
        val restartIntent = Intent(appContext, StartActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        appContext.startActivity(restartIntent)
        android.os.Process.killProcess(android.os.Process.myPid())
        exitProcess(0)
    }

    private fun clearDocumentFolderContents(folder: DocumentFile) {
        folder.listFiles().forEach { child ->
            runCatching { child.delete() }
        }
    }
}
