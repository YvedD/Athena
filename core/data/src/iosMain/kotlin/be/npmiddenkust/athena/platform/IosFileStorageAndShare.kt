package be.npmiddenkust.athena.platform

import be.npmiddenkust.athena.BuiltExchangePackage
import be.npmiddenkust.athena.SurveyExportPayload
import be.npmiddenkust.athena.UserProfile
import be.npmiddenkust.athena.data.AthenaFileStorage
import be.npmiddenkust.athena.data.IosFileStorage
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.setValue
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.QuickLook.QLPreviewController
import platform.QuickLook.QLPreviewControllerDataSourceProtocol
import platform.QuickLook.QLPreviewItemProtocol
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Ingelezen JSON-bestand afkomstig van iOS [UIDocumentPickerViewController].
 */
data class PickedIosJsonFile(
    val displayName: String,
    val rawJson: String,
)

/**
 * Volledige iOS bestandsbeheer-, deel-, import- en PDF-weergavehelper rond [IosFileStorage]:
 * - Beheert `Documents/Athena/{sounds,maps,logs,imports,exports,errors,assets,results}`
 * - Exporteert en deelt CSV/GeoJSON/JSON (incl. e-mailbijlage) via [UIActivityViewController]
 * - Importeert één of meerdere `.json`-inzendingen via [UIDocumentPickerViewController]
 * - Opent het gebundelde steenuilprotocol-PDF via [QLPreviewController].
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosFileStorageAndShare(
    val storage: IosFileStorage = IosFileStorage(),
) : AthenaFileStorage by storage {

    private val fileManager: NSFileManager = NSFileManager.defaultManager

    // Sterke referenties op delegates/datasources zolang modale iOS-controllers actief zijn
    private var activeDocumentPickerDelegate: NSObject? = null
    private var activeQuickLookDataSource: NSObject? = null

    /**
     * Ruimt alle submappen van `Documents/Athena` op behalve de opgegeven mappen (standaard `maps`)
     * en herstelt ontbrekende submappen.
     */
    suspend fun clearSubfoldersPreserving(
        preservedFolders: Set<String> = setOf("maps"),
    ): Boolean = withContext(Dispatchers.IO) {
        storage.ensureStructure()
        val root = storage.currentStorageToken() ?: return@withContext false
        storage.subFolders.forEach { folderName ->
            if (folderName in preservedFolders) return@forEach
            val folderPath = "$root/$folderName"
            val entries = fileManager.contentsOfDirectoryAtPath(folderPath, error = null) ?: return@forEach
            entries.forEach { entry ->
                val childName = entry as? String ?: return@forEach
                fileManager.removeItemAtPath("$folderPath/$childName", error = null)
            }
        }
        storage.ensureStructure()
    }

    /**
     * Schrijft een tekstbestand naar `Documents/Athena/[folder]/[fileName]` en opent het iOS-deelblad
     * (`UIActivityViewController`), iPad-veilig via `popoverPresentationController`.
     */
    fun shareTextFile(
        fileName: String,
        content: String,
        folder: String = "exports",
        subject: String? = null,
        bodyText: String? = null,
        onError: (String) -> Unit = {},
    ) {
        val root = storage.currentStorageToken()
        if (root == null) {
            onError("Kon iOS Documents-map niet openen voor export.")
            return
        }
        val dirPath = "$root/$folder"
        fileManager.createDirectoryAtPath(
            path = dirPath,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        val fullPath = "$dirPath/$fileName"
        val ok = NSString.create(string = content).writeToFile(
            path = fullPath,
            atomically = true,
            encoding = NSUTF8StringEncoding,
            error = null,
        )
        if (!ok) {
            onError("Kon exportbestand $fileName niet opslaan.")
            return
        }
        shareFileAtPath(
            filePath = fullPath,
            subject = subject,
            bodyText = bodyText,
            onError = onError,
        )
    }

    /**
     * Deelt een [SurveyExportPayload] (CSV of GeoJSON) via het iOS-deelblad.
     */
    fun shareSurveyExport(
        payload: SurveyExportPayload,
        onError: (String) -> Unit = {},
    ) {
        shareTextFile(
            fileName = payload.fileName,
            content = payload.content,
            folder = "exports",
            subject = "Athena export — ${payload.fileName}",
            onError = onError,
        )
    }

    /**
     * Deelt een uitwisselingspakket ([BuiltExchangePackage]) als JSON-bestand (bv. via Mail of Bestanden).
     */
    fun shareExchangePackage(
        pkg: BuiltExchangePackage,
        profile: UserProfile? = null,
        onError: (String) -> Unit = {},
    ) {
        val observerLabel = profile?.fullName?.takeIf { it.isNotBlank() } ?: "Athena-waarnemer"
        val subject = "Athena steenuil-uitwisseling — $observerLabel"
        val body = buildString {
            append(pkg.summaryText)
            val coordinatorEmail = profile?.coordinatorEmail?.trim().orEmpty()
            if (coordinatorEmail.isNotEmpty()) {
                append("\n\nProjectverantwoordelijke: ")
                append(coordinatorEmail)
            }
        }
        shareTextFile(
            fileName = pkg.fileName,
            content = pkg.jsonContent,
            folder = "exports",
            subject = subject,
            bodyText = body,
            onError = onError,
        )
    }

    /**
     * Presenteert [UIActivityViewController] voor een lokaal bestandspad.
     */
    fun shareFileAtPath(
        filePath: String,
        subject: String? = null,
        bodyText: String? = null,
        onError: (String) -> Unit = {},
    ) {
        val fileUrl = NSURL.fileURLWithPath(filePath)
        val items = buildList<Any> {
            if (!bodyText.isNullOrBlank()) add(bodyText)
            add(fileUrl)
        }
        dispatch_async(dispatch_get_main_queue()) {
            val presenter = topMostViewController()
            if (presenter == null) {
                onError("Geen actief scherm gevonden om het deelvenster te tonen.")
                return@dispatch_async
            }
            val activityVc = UIActivityViewController(
                activityItems = items,
                applicationActivities = null,
            )
            if (!subject.isNullOrBlank()) {
                activityVc.setValue(subject, forKey = "subject")
            }
            // iPad vereist een popover-anker zodat UIActivityViewController nooit crasht
            activityVc.popoverPresentationController?.let { popover ->
                popover.sourceView = presenter.view
                val bounds = presenter.view.bounds
                val (cx, cy) = bounds.useContents { (size.width / 2.0) to (size.height / 2.0) }
                popover.sourceRect = CGRectMake(cx, cy, 1.0, 1.0)
            }
            presenter.presentViewController(activityVc, animated = true, completion = null)
        }
    }

    /**
     * Opent de iOS-documentkiezer ([UIDocumentPickerViewController]) om één of meerdere
     * `.json`-uitwisselingsbestanden te selecteren en in te lezen.
     */
    fun pickJsonFiles(
        allowMultiple: Boolean = true,
        onPicked: (List<PickedIosJsonFile>) -> Unit,
        onCancelled: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        dispatch_async(dispatch_get_main_queue()) {
            val presenter = topMostViewController()
            if (presenter == null) {
                onError("Geen actief scherm gevonden om de bestandskiezer te openen.")
                return@dispatch_async
            }

            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>,
                ) {
                    activeDocumentPickerDelegate = null
                    val results = mutableListOf<PickedIosJsonFile>()
                    didPickDocumentsAtURLs.forEach { rawUrl ->
                        val url = rawUrl as? NSURL ?: return@forEach
                        val accessed = url.startAccessingSecurityScopedResource()
                        try {
                            val path = url.path ?: return@forEach
                            val content = NSString.stringWithContentsOfFile(
                                path = path,
                                encoding = NSUTF8StringEncoding,
                                error = null,
                            ) ?: return@forEach
                            val displayName = url.lastPathComponent ?: "import.json"
                            results.add(PickedIosJsonFile(displayName = displayName, rawJson = content))
                        } finally {
                            if (accessed) {
                                url.stopAccessingSecurityScopedResource()
                            }
                        }
                    }
                    if (results.isNotEmpty()) {
                        onPicked(results)
                    } else {
                        onError("Kon de geselecteerde JSON-bestanden niet lezen.")
                    }
                }

                override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                    activeDocumentPickerDelegate = null
                    onCancelled()
                }
            }

            activeDocumentPickerDelegate = delegate
            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = listOf(UTTypeJSON, UTTypePlainText),
                asCopy = true,
            )
            picker.allowsMultipleSelection = allowMultiple
            picker.delegate = delegate
            presenter.presentViewController(picker, animated = true, completion = null)
        }
    }

    /**
     * Opent het gebundelde steenuil-veldprotocol (`verwaerde_et_al_1999_steenuil_protocol.pdf`)
     * via Apple QuickLook ([QLPreviewController]).
     */
    fun openProtocolPdf(onError: (String) -> Unit = {}) {
        val pdfUrl = ensureCachedProtocolPdfUrl()
        if (pdfUrl == null) {
            onError("Protocol-PDF (Verwaerde et al., 1999) werd niet gevonden in de app-bundel.")
            return
        }

        dispatch_async(dispatch_get_main_queue()) {
            val presenter = topMostViewController()
            if (presenter == null) {
                onError("Geen actief scherm gevonden om de protocol-PDF te openen.")
                return@dispatch_async
            }

            val previewItem = object : NSObject(), QLPreviewItemProtocol {
                override fun previewItemURL(): NSURL = pdfUrl
                override fun previewItemTitle(): String = PROTOCOL_PDF_TITLE
            }
            val dataSource = object : NSObject(), QLPreviewControllerDataSourceProtocol {
                override fun numberOfPreviewItemsInPreviewController(controller: QLPreviewController): Long = 1L

                override fun previewController(
                    controller: QLPreviewController,
                    previewItemAtIndex: Long,
                ): QLPreviewItemProtocol = previewItem
            }

            activeQuickLookDataSource = dataSource
            val previewController = QLPreviewController().apply {
                this.dataSource = dataSource
            }
            presenter.presentViewController(previewController, animated = true, completion = null)
        }
    }

    private fun ensureCachedProtocolPdfUrl(): NSURL? {
        val bundle = NSBundle.mainBundle
        val sourcePath = bundle.pathForResource(PROTOCOL_PDF_NAME, ofType = "pdf")
            ?: findBundlePdfCandidate(bundle.resourcePath)
            ?: return null

        val cachesUrl = fileManager.URLForDirectory(
            directory = NSCachesDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        ) ?: return NSURL.fileURLWithPath(sourcePath)

        val docsCacheDir = "${cachesUrl.path}/docs"
        fileManager.createDirectoryAtPath(
            path = docsCacheDir,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        val targetPath = "$docsCacheDir/$PROTOCOL_PDF_CACHED_NAME"
        if (!fileManager.fileExistsAtPath(targetPath)) {
            fileManager.copyItemAtPath(sourcePath, toPath = targetPath, error = null)
        }
        return if (fileManager.fileExistsAtPath(targetPath)) {
            NSURL.fileURLWithPath(targetPath)
        } else {
            NSURL.fileURLWithPath(sourcePath)
        }
    }

    private fun findBundlePdfCandidate(resourcePath: String?): String? {
        if (resourcePath == null) return null
        val candidates = listOf(
            "$resourcePath/compose-resources/composeResources/be.npmiddenkust.athena.designsystem.resources/files/$PROTOCOL_PDF_NAME.pdf",
            "$resourcePath/composeResources/be.npmiddenkust.athena.designsystem.resources/files/$PROTOCOL_PDF_NAME.pdf",
            "$resourcePath/files/$PROTOCOL_PDF_NAME.pdf",
            "$resourcePath/$PROTOCOL_PDF_NAME.pdf",
        )
        return candidates.firstOrNull { fileManager.fileExistsAtPath(it) }
    }

    companion object {
        private const val PROTOCOL_PDF_NAME = "verwaerde_et_al_1999_steenuil_protocol"
        private const val PROTOCOL_PDF_CACHED_NAME = "Verwaerde-et-al-1999-Steenuilprotocol-Oriolus.pdf"
        private const val PROTOCOL_PDF_TITLE = "Steenuilprotocol (Verwaerde et al., 1999)"

        /**
         * Zoekt de bovenste actieve [UIViewController] op via de huidige iOS [UIWindowScene].
         */
        fun topMostViewController(): UIViewController? {
            val scenes = UIApplication.sharedApplication.connectedScenes
            val keyWindow = scenes
                .mapNotNull { it as? UIWindowScene }
                .flatMap { scene -> scene.windows.mapNotNull { w -> w as? UIWindow } }
                .firstOrNull { it.isKeyWindow() }
                ?: scenes
                    .mapNotNull { it as? UIWindowScene }
                    .flatMap { scene -> scene.windows.mapNotNull { w -> w as? UIWindow } }
                    .firstOrNull()

            var current = keyWindow?.rootViewController ?: return null
            while (true) {
                val presented = current.presentedViewController ?: break
                current = presented
            }
            return current
        }
    }
}
