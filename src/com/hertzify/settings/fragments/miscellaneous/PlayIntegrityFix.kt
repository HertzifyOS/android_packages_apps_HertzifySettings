@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hertzify.settings.fragments.miscellaneous

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.android.internal.logging.nano.MetricsProto
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settingslib.spa.framework.theme.SettingsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private const val TAG = "PlayIntegrityFix"

private const val MENU_IMPORT = 1
private const val MENU_EXPORT = 2
private const val MENU_DELETE = 3

private object PifKeys {
    const val CONFIG = "spoof_pif_config"
    const val PHOTOS = "spoof_pif_photos"
    const val PREF_SERIES = "spoof_pif_series"
    const val PREF_DEVICE = "spoof_pif_device"
    const val PREF_CHANNEL = "spoof_pif_channel"
    const val CACHE = "spoof_pif_device_cache"
    const val CACHE_TIMESTAMP = "spoof_pif_device_timestamp"
    const val SPOOF_BUILD = "spoofBuild"
    const val SPOOF_PROPS = "spoofProps"
    const val SPOOF_PROVIDER = "spoofProvider"
    const val SPOOF_SIGNATURE = "spoofSignature"
    const val SPOOF_VENDING_BUILD = "spoofVendingBuild"
    const val SPOOF_VENDING_SDK = "spoofVendingSdk"
    const val DEBUG = "DEBUG"
    const val VERBOSE_LOGS = "verboseLogs"
}

private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000
private const val MAX_IMPORT_BYTES = 64 * 1024
private const val OTA_HEADER_BYTES = 16 * 1024
private const val CANARY_EXPIRY_DAYS = 42L

private const val GOOGLE_URL = "https://developer.android.com"
private const val FLASH_URL = "https://flash.android.com"
private const val FLASH_API = "https://content-flashstation-pa.googleapis.com/v1/builds"
private const val PIXEL_BULLETIN_URL = "https://source.android.com/docs/security/bulletin/pixel"

private val FINGERPRINT_FORMAT_REGEX = Regex(
    """^[^/:\s]+/[^/:\s]+/[^/:\s]+:[^/:\s]+/[^/:\s]+/[^/:\s]+:[^/:\s]+/[^/:\s]+$"""
)
private val BUILD_DATE_REGEX = Regex("""[A-Z0-9]+\.(\d{2})(\d{2})(\d{2})\.""")
private val VERSIONS_REGEX = Regex("""(?:https://developer\.android\.com)?/about/versions/(\d+)""")
private val DEVICE_ROW_REGEX = Regex(
    """<tr id="([^"]+)">\s*<td[^>]*>([^<]+)</td>""",
    RegexOption.DOT_MATCHES_ALL
)
private val BETA_OTA_LINK_REGEX = Regex(
    """href="(https://dl\.google\.com/[^"]*ota/([^/"]+)_beta[^"]*?\.zip)""""
)
private val API_KEY_REGEX = Regex("""AIza[0-9A-Za-z_-]{35}""")

private val DEVICE_MODEL_MAP = mapOf(
    "oriole" to "Pixel 6",
    "raven" to "Pixel 6 Pro",
    "bluejay" to "Pixel 6a",
    "panther" to "Pixel 7",
    "cheetah" to "Pixel 7 Pro",
    "lynx" to "Pixel 7a",
    "felix" to "Pixel Fold",
    "tangorpro" to "Pixel Tablet",
    "shiba" to "Pixel 8",
    "husky" to "Pixel 8 Pro",
    "akita" to "Pixel 8a",
    "tokay" to "Pixel 9",
    "caiman" to "Pixel 9 Pro",
    "komodo" to "Pixel 9 Pro XL",
    "comet" to "Pixel 9 Pro Fold",
    "tegu" to "Pixel 9a",
    "frankel" to "Pixel 10",
    "blazer" to "Pixel 10 Pro",
    "mustang" to "Pixel 10 Pro XL",
    "rango" to "Pixel 10 Pro Fold",
    "stallion" to "Pixel 10a",
    "cubs" to "Pixel 11",
    "grizzly" to "Pixel 11 Pro",
    "kodiak" to "Pixel 11 Pro XL",
    "yogi" to "Pixel 11 Pro Fold",
    "formosan" to "Pixel 11a",
    "galago" to "Pixel 12",
    "sasquatch" to "Pixel 12 Pro",
    "silverback" to "Pixel 12 Pro XL",
    "capuchin" to "Pixel 12 Pro Fold",
)

data class PifDevice(val model: String, val product: String, val device: String)

data class PifCatalog(val devices: List<PifDevice>, val otaUrls: Map<String, String>)

enum class PifChannel(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    CANARY("canary", "Canary"),
    BETA("beta", "Beta");

    companion object {
        fun fromId(id: String?): PifChannel = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class PixelSeries(
    val id: String,
    val badge: String,
    val label: String,
    val devices: List<String>
) {
    ALL("all", "All", "All Pixels", emptyList()),
    PIXEL_6("6", "6", "Pixel 6", listOf("bluejay", "oriole", "raven")),
    PIXEL_7("7", "7", "Pixel 7", listOf("lynx", "panther", "cheetah", "felix", "tangorpro")),
    PIXEL_8("8", "8", "Pixel 8", listOf("akita", "shiba", "husky")),
    PIXEL_9("9", "9", "Pixel 9", listOf("tegu", "tokay", "caiman", "komodo", "comet")),
    PIXEL_10("10", "10", "Pixel 10", listOf("stallion", "frankel", "blazer", "mustang", "rango")),
    PIXEL_11("11", "11", "Pixel 11", listOf("formosan", "cubs", "grizzly", "kodiak", "yogi")),
    PIXEL_12("12", "12", "Pixel 12", listOf("galago", "sasquatch", "silverback", "capuchin"));

    fun matches(device: String): Boolean = this == ALL || device in devices

    companion object {
        fun fromId(id: String?): PixelSeries = entries.firstOrNull { it.id == id } ?: ALL
    }
}

private data class CandidateBuild(
    val model: String,
    val product: String,
    val device: String,
    val id: String,
    val incremental: String,
    val release: String,
    val trackId: String,
    val trackName: String = "",
    val factoryImageUrl: String = "",
    val isCanary: Boolean,
    val isActive: Boolean,
    val explicitFingerprint: String? = null,
    val explicitSecurityPatch: String? = null
) {
    fun buildDate(): LocalDate? = parseBuildDate(id)

    fun isExpired(): Boolean {
        if (!isCanary) return false
        val date = fetchFactoryImageReleaseDate(factoryImageUrl) ?: buildDate() ?: return false
        return ChronoUnit.DAYS.between(date, LocalDate.now()) > CANARY_EXPIRY_DAYS
    }
}

private data class FreshnessLine(val text: String, val warning: Boolean, val expired: Boolean)

class PlayIntegrityFix : SettingsPreferenceFragment() {

    private val reloadTrigger = mutableStateOf(0)

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) confirmImport(uri) }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) performExport(uri) }

    override fun getMetricsCategory(): Int = MetricsProto.MetricsEvent.HERTZIFY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.spoof_pif_title)
        setHasOptionsMenu(true)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        menu.add(0, MENU_IMPORT, 0, R.string.spoof_pif_import_title)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.add(0, MENU_EXPORT, 1, R.string.spoof_pif_export_title)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.add(0, MENU_DELETE, 2, deleteMenuTitle())
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onPrepareOptionsMenu(menu: Menu) {
        super.onPrepareOptionsMenu(menu)
        menu.findItem(MENU_DELETE)?.isEnabled =
            PlayIntegrityFix.readConfig(requireContext()).isNotEmpty()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        MENU_IMPORT -> {
            importLauncher.launch(arrayOf("*/*"))
            true
        }
        MENU_EXPORT -> {
            exportLauncher.launch("pif_config.json")
            true
        }
        MENU_DELETE -> {
            confirmDelete()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private fun deleteMenuTitle(): CharSequence {
        val title = getString(R.string.spoof_pif_delete_button)
        return SpannableString(title).apply {
            setSpan(
                ForegroundColorSpan(
                    com.android.settingslib.Utils.getColorAttrDefaultColor(
                        requireContext(), android.R.attr.colorError
                    )
                ),
                0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    private fun toast(message: String, long: Boolean = false) {
        if (isAdded) {
            Toast.makeText(
                requireContext(), message,
                if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun onConfigChanged() {
        reloadTrigger.value += 1
        if (isAdded) requireActivity().invalidateOptionsMenu()
    }

    private fun confirmImport(uri: Uri) {
        android.app.AlertDialog.Builder(requireContext())
            .setTitle(R.string.spoof_pif_import_title)
            .setMessage(R.string.spoof_pif_import_confirm)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.spoof_pif_import_title) { _, _ -> runImport(uri) }
            .show()
    }

    private fun runImport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { PlayIntegrityFix.importConfig(context, uri) }
            }
            result.onSuccess {
                toast(context.getString(R.string.spoof_pif_imported_success))
                onConfigChanged()
            }.onFailure { toast(it.message.orEmpty(), long = true) }
        }
    }

    private fun confirmDelete() {
        android.app.AlertDialog.Builder(requireContext())
            .setTitle(R.string.spoof_pif_delete_confirm_title)
            .setMessage(R.string.spoof_pif_delete_confirm_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.spoof_pif_delete_button) { _, _ -> runDelete() }
            .show()
    }

    private fun runDelete() {
        val context = requireContext()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { PlayIntegrityFix.deleteConfig(context) }
            }
            result.onSuccess {
                toast(context.getString(R.string.spoof_pif_delete_success))
                onConfigChanged()
            }.onFailure { toast(it.message.orEmpty(), long = true) }
        }
    }

    private fun performExport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = Settings.Secure.getString(context.contentResolver, PifKeys.CONFIG)
                        ?.takeIf { it.isNotBlank() } ?: "{}"
                    val text = JSONObject(raw).toString(2).toByteArray(Charsets.UTF_8)
                    val output = context.contentResolver.openOutputStream(uri, "wt")
                        ?: error("Unable to open destination")
                    output.use { it.write(text) }
                }.isSuccess
            }
            toast(
                context.getString(
                    if (success) R.string.spoof_pif_export_success
                    else R.string.spoof_pif_export_failed
                )
            )
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            SettingsTheme {
                PlayIntegrityFixScreen(reloadKey = reloadTrigger.value)
            }
        }
    }

    companion object {
        const val PIF_CONFIG_KEY = PifKeys.CONFIG
        const val PHOTOS_CONFIG_KEY = PifKeys.PHOTOS

        private const val GMS_PACKAGE = "com.google.android.gms"
        private const val GMS_UNSTABLE_PACKAGE = "com.google.android.gms.unstable"
        private const val VENDING_PACKAGE = "com.android.vending"
        private const val PHOTOS_PACKAGE = "com.google.android.apps.photos"

        val ADVANCED_FLAGS: Map<String, Boolean> = linkedMapOf(
            PifKeys.SPOOF_BUILD to true,
            PifKeys.SPOOF_PROPS to true,
            PifKeys.SPOOF_PROVIDER to false,
            PifKeys.SPOOF_SIGNATURE to false,
            PifKeys.SPOOF_VENDING_BUILD to true,
            PifKeys.SPOOF_VENDING_SDK to false,
        )

        private val PRESERVED_KEYS: Set<String> =
            ADVANCED_FLAGS.keys + listOf(PifKeys.DEBUG, PifKeys.VERBOSE_LOGS)

        fun readConfig(context: Context): Map<String, String> {
            val content = Settings.Secure.getString(context.contentResolver, PifKeys.CONFIG)
                ?.takeIf { it.isNotBlank() } ?: return emptyMap()
            return runCatching {
                val json = JSONObject(content)
                json.keys().asSequence().associateWith { json.optString(it, "") }
            }.getOrDefault(emptyMap())
        }

        fun isFlagOn(config: Map<String, String>, key: String): Boolean =
            config[key]?.let { it == "true" || it == "1" } ?: (ADVANCED_FLAGS[key] ?: false)

        fun isPhotosSpoofed(context: Context): Boolean =
            Settings.Secure.getInt(context.contentResolver, PifKeys.PHOTOS, 1) != 0

        fun setPhotosSpoofed(context: Context, enabled: Boolean) {
            Settings.Secure.putInt(context.contentResolver, PifKeys.PHOTOS, if (enabled) 1 else 0)
            restartTargetPackages(context, includePhotos = true)
        }

        fun updateConfig(context: Context, key: String, value: Any) {
            val json = currentJson(context)
            json.put(key, value)
            writeConfig(context, json)
            restartTargetPackages(context)
        }

        fun resetAdvancedFlags(context: Context) {
            val json = currentJson(context)
            ADVANCED_FLAGS.forEach { (k, v) -> json.put(k, v.toString()) }
            writeConfig(context, json)
            restartTargetPackages(context)
        }

        fun importConfig(context: Context, uri: Uri) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: ByteArray(0)
            require(bytes.isNotEmpty()) { context.getString(R.string.spoof_pif_import_empty) }
            require(bytes.size <= MAX_IMPORT_BYTES) { context.getString(R.string.spoof_pif_import_too_big) }
            require(!bytes.contains(0.toByte())) { context.getString(R.string.spoof_pif_import_binary) }

            val json = normalizePifPayload(context, bytes.toString(StandardCharsets.UTF_8))
            writeConfig(context, json)
            restartTargetPackages(context)
        }

        fun deleteConfig(context: Context) {
            writeConfig(context, null)
            restartTargetPackages(context)
        }

        fun applyFetched(context: Context, fetched: JSONObject) {
            val existing = readConfig(context)
            PRESERVED_KEYS.forEach { key -> existing[key]?.let { fetched.put(key, it) } }
            ADVANCED_FLAGS.forEach { (k, v) -> if (!fetched.has(k)) fetched.put(k, v.toString()) }
            writeConfig(context, fetched)
            restartTargetPackages(context)
        }

        private fun currentJson(context: Context): JSONObject {
            val raw = Settings.Secure.getString(context.contentResolver, PifKeys.CONFIG).orEmpty()
            return runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        }

        private fun writeConfig(context: Context, json: JSONObject?) {
            val text = json?.takeIf { it.length() > 0 }?.toString(2)
            Settings.Secure.putString(context.contentResolver, PifKeys.CONFIG, text)
        }

        private fun restartTargetPackages(context: Context, includePhotos: Boolean = false) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            buildList {
                add(GMS_UNSTABLE_PACKAGE)
                add(GMS_PACKAGE)
                add(VENDING_PACKAGE)
                if (includePhotos) add(PHOTOS_PACKAGE)
            }.forEach { pkg -> runCatching { am.forceStopPackage(pkg) } }
        }

        private fun normalizePifPayload(context: Context, raw: String): JSONObject {
            val trimmed = raw.trim()
            require(trimmed.isNotEmpty()) { context.getString(R.string.spoof_pif_import_empty) }

            val json = if (trimmed.startsWith("{")) {
                JSONObject(trimmed)
            } else {
                JSONObject().apply {
                    trimmed.lines().forEach { line ->
                        val stripped = line.trim()
                        if (stripped.isEmpty() || stripped.startsWith("#") || stripped.startsWith("//")) {
                            return@forEach
                        }
                        val eq = stripped.indexOf('=')
                        if (eq > 0) {
                            val key = stripped.substring(0, eq).trim()
                            val value = stripped.substring(eq + 1).trim().substringBefore('#').trim()
                            if (key.isNotEmpty()) put(key, value)
                        }
                    }
                }
            }

            require(json.length() > 0) { context.getString(R.string.spoof_pif_import_no_entries) }
            val fp = json.optString("FINGERPRINT", "").trim()
            if (fp.isNotEmpty()) {
                require(FINGERPRINT_FORMAT_REGEX.matches(fp)) {
                    context.getString(R.string.spoof_pif_error_bad_fingerprint, fp)
                }
            }
            return json
        }
    }
}

private object PifFetcher {

    sealed class PifResult {
        data class Success(val model: String, val json: JSONObject) : PifResult()
        data class Error(val message: String) : PifResult()
    }

    fun loadCatalog(context: Context, forceRefresh: Boolean): PifCatalog {
        val cached = readCache(context)
        if (!forceRefresh && cached != null && cached.devices.isNotEmpty() && isCacheFresh(context)) {
            return cached
        }

        val scraped = runCatching { scrapeCatalog(fetchText(FLASH_URL)) }
            .onFailure { Log.w(TAG, "Catalog refresh failed: ${it.message}") }
            .getOrNull()

        if (scraped != null) {
            writeCache(context, scraped)
            return scraped
        }
        return cached ?: PifCatalog(
            DEVICE_MODEL_MAP.map { (dev, model) -> PifDevice(model, "${dev}_beta", dev) },
            emptyMap()
        )
    }

    fun fetchPif(
        context: Context,
        catalog: PifCatalog,
        series: PixelSeries,
        channel: PifChannel,
        specificDevice: String
    ): PifResult {
        val apiKey = extractApiKey(fetchText(FLASH_URL))
            ?: return PifResult.Error(context.getString(R.string.spoof_pif_error_no_apikey))

        val byDevice = catalog.devices.associateBy { it.device }
        val pool = when {
            specificDevice.isNotEmpty() -> listOfNotNull(byDevice[specificDevice])
            series == PixelSeries.ALL -> catalog.devices
            else -> series.devices.mapNotNull { byDevice[it] }
        }

        var build = selectBest(pool, apiKey, channel, catalog.otaUrls)
        if (build == null && specificDevice.isEmpty() && series != PixelSeries.ALL) {
            Log.w(TAG, "No builds for series ${series.id}, falling back to other Pixels")
            build = selectBest(
                catalog.devices.filter { !series.matches(it.device) },
                apiKey, channel, catalog.otaUrls
            )
        }
        val b = build ?: return PifResult.Error(
            context.getString(R.string.spoof_pif_error_no_build, specificDevice.ifEmpty { series.label })
        )

        val fingerprint = b.explicitFingerprint
            ?: "google/${b.product}/${b.device}:${b.release}/${b.id}/${b.incremental}:user/release-keys"
        val patch = b.explicitSecurityPatch ?: securityPatchFor(b)
        val sdk = resolveInitialSdk(b.device, b.model)
        val releaseDate = fetchFactoryImageReleaseDate(b.factoryImageUrl) ?: b.buildDate()
        val expiry = if (b.isCanary) releaseDate?.plusDays(CANARY_EXPIRY_DAYS) else null
        val trackSummary = b.trackName.ifEmpty {
            if (b.isCanary) "Android Canary (${b.trackId})" else "Android ${b.release} Beta (${b.trackId})"
        }

        val json = JSONObject().apply {
            put("MANUFACTURER", "Google")
            put("BRAND", "google")
            put("MODEL", b.model)
            put("PRODUCT", b.product)
            put("DEVICE", b.device)
            put("FINGERPRINT", fingerprint)
            put("SECURITY_PATCH", patch)
            put("DEVICE_INITIAL_SDK_INT", sdk)
            put("ro.board.first_api_level", "32")
            put("ro.product.first_api_level", sdk)
            releaseDate?.let { put("RELEASE_DATE", it.toString()) }
            expiry?.let { put("ESTIMATED_EXPIRY", it.toString()) }
            put("RELEASE_TRACK", trackSummary)
        }
        return PifResult.Success(b.model, json)
    }

    private fun scrapeCatalog(flashHtml: String): PifCatalog {
        val discovered = LinkedHashMap<String, PifDevice>()
        val ota = LinkedHashMap<String, String>()

        try {
            val versionsHtml = fetchText("$GOOGLE_URL/about/versions")
            val known = VERSIONS_REGEX.findAll(versionsHtml)
                .map { it.groupValues[1].toInt() }
                .toSet()
                .sortedDescending()
            val maxVersion = known.firstOrNull()
            val versions = if (maxVersion != null) listOf(maxVersion + 1) + known else emptyList()

            var firstHit = -1
            for (version in versions) {
                if (firstHit > 0 && version < firstHit - 1) break
                try {
                    val html = fetchText("$GOOGLE_URL/about/versions/$version")
                    val pages = Regex(
                        """href="(/about/versions/$version(?:/qpr(\d+))?/download(?:-ota)?)""""
                    ).findAll(html)
                        .map { it.groupValues[1] to (it.groupValues[2].toIntOrNull() ?: 0) }
                        .toList()
                    if (pages.isEmpty()) continue

                    val probed = (pages.map { it.second }.toSet() + listOf(4, 3, 2, 1, 0))
                        .sortedDescending()
                    for (qpr in probed) {
                        val linked = pages.filter { it.second == qpr }.map { it.first }
                        val defaults = if (qpr > 0) {
                            listOf(
                                "/about/versions/$version/qpr$qpr/download-ota",
                                "/about/versions/$version/qpr$qpr/download"
                            )
                        } else {
                            listOf(
                                "/about/versions/$version/download-ota",
                                "/about/versions/$version/download"
                            )
                        }
                        for (path in (linked + defaults).distinct()) {
                            try {
                                val page = fetchText("$GOOGLE_URL$path")
                                parseDeviceTable(page).forEach { discovered.putIfAbsent(it.device, it) }
                                BETA_OTA_LINK_REGEX.findAll(page).forEach { m ->
                                    ota.putIfAbsent(m.groupValues[2], m.groupValues[1])
                                }
                                if (firstHit < 0 && discovered.isNotEmpty()) firstHit = version
                            } catch (e: Exception) {
                                Log.w(TAG, "Skip $path: ${e.message}")
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Skip version $version: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Version scrape failed, using FlashStation/static catalog: ${e.message}")
        }

        parseFlashStationCatalog(flashHtml).forEach { discovered.putIfAbsent(it.device, it) }
        DEVICE_MODEL_MAP.forEach { (dev, model) ->
            discovered.putIfAbsent(dev, PifDevice(model, "${dev}_beta", dev))
        }
        return PifCatalog(discovered.values.toList(), ota)
    }

    private fun parseDeviceTable(html: String): List<PifDevice> {
        val seen = mutableSetOf<String>()
        return DEVICE_ROW_REGEX.findAll(html).mapNotNull { m ->
            val device = m.groupValues[1]
            if (!seen.add(device)) return@mapNotNull null
            PifDevice(m.groupValues[2].trim().ifEmpty { device }, "${device}_beta", device)
        }.toList()
    }

    private fun parseFlashStationCatalog(flashHtml: String): List<PifDevice> {
        return try {
            val jsUrl = Regex("""src="(https://www\.gstatic\.com/_/flashstation/_/js/[^"]+)"""")
                .find(flashHtml)?.groupValues?.get(1) ?: return emptyList()
            val js = URL(jsUrl).readText(StandardCharsets.UTF_8)
            val seen = mutableSetOf<String>()
            Regex("""displayName:"(Pixel[^"]+)"[^}]{0,300}?la:"([a-z0-9_]+)"""")
                .findAll(js)
                .mapNotNull { m ->
                    val device = m.groupValues[2].trim()
                    if (device.isEmpty() || !seen.add(device)) return@mapNotNull null
                    val raw = m.groupValues[1].replace(Regex("""\s*\([^)]*\)\s*$"""), "").trim()
                    PifDevice(DEVICE_MODEL_MAP[device] ?: raw.ifEmpty { device }, "${device}_beta", device)
                }.toList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun selectBest(
        devices: List<PifDevice>,
        apiKey: String,
        channel: PifChannel,
        ota: Map<String, String>
    ): CandidateBuild? {
        val ordered = if (devices.size <= 1) devices else devices.shuffled()

        if (channel == PifChannel.BETA) {
            for (d in ordered) {
                val builds = fetchDeviceBuilds(d, apiKey)
                val flashBeta = pickFlashBeta(builds)
                val otaBeta = ota[d.device]?.let { otaCandidate(d, it) }
                val best = if (flashBeta != null && otaBeta != null) {
                    if (incOf(flashBeta) >= incOf(otaBeta)) flashBeta else otaBeta
                } else {
                    flashBeta ?: otaBeta
                }
                if (best != null) return best
            }
        }

        var freshBeta: CandidateBuild? = null
        var expiredCanary: CandidateBuild? = null
        var newestCanary: CandidateBuild? = null

        for (d in ordered) {
            val builds = fetchDeviceBuilds(d, apiKey)
            if (builds.isEmpty()) continue

            val otaBeta = if (channel == PifChannel.AUTO) ota[d.device]?.let { otaCandidate(d, it) } else null
            val flashBeta = pickFlashBeta(builds)
            val newestBeta = if (flashBeta != null && otaBeta != null) {
                if (incOf(otaBeta) >= incOf(flashBeta)) otaBeta else flashBeta
            } else {
                otaBeta ?: flashBeta
            }

            val activeCanary = builds.firstOrNull { it.isCanary && it.isActive }
            if (activeCanary != null) {
                if (channel == PifChannel.CANARY) return activeCanary
                if (!activeCanary.isExpired()) {
                    return if (newestBeta != null && incOf(newestBeta) > incOf(activeCanary)) {
                        newestBeta
                    } else {
                        activeCanary
                    }
                }
                if (expiredCanary == null) expiredCanary = activeCanary
            }

            if (channel == PifChannel.AUTO && newestBeta != null && freshBeta == null) {
                freshBeta = newestBeta
            }

            val canary = builds.firstOrNull { it.isCanary }
            if (canary != null && incOf(canary) > (newestCanary?.let { incOf(it) } ?: -1L)) {
                newestCanary = canary
            }

            if (freshBeta == null) freshBeta = builds.firstOrNull { it.isActive }
        }

        return if (channel == PifChannel.CANARY) {
            expiredCanary ?: newestCanary ?: freshBeta
        } else {
            freshBeta ?: expiredCanary ?: newestCanary
        }
    }

    private fun pickFlashBeta(builds: List<CandidateBuild>): CandidateBuild? =
        builds.firstOrNull { !it.isCanary && it.isActive && it.release != "DEV" }
            ?: builds.firstOrNull { !it.isCanary && it.isActive }

    private fun incOf(b: CandidateBuild): Long = b.incremental.toLongOrNull() ?: 0L

    private fun otaCandidate(d: PifDevice, otaUrl: String): CandidateBuild? {
        val (fp, patch) = fetchOtaMetadata(otaUrl) ?: return null
        val parts = fp.split("/", ":")
        return CandidateBuild(
            model = d.model,
            product = d.product,
            device = d.device,
            id = parts.getOrNull(4).orEmpty(),
            incremental = parts.getOrNull(5).orEmpty(),
            release = parts.getOrNull(3) ?: "17",
            trackId = "beta-ota",
            isCanary = false,
            isActive = true,
            explicitFingerprint = fp,
            explicitSecurityPatch = patch
        )
    }

    private fun fetchText(url: String): String = URL(url).readText(StandardCharsets.UTF_8)

    private fun fetchDeviceBuilds(d: PifDevice, apiKey: String): List<CandidateBuild> = try {
        val conn = URL("$FLASH_API?product=${d.product}&key=$apiKey").openConnection().apply {
            setRequestProperty("Referer", FLASH_URL)
            setRequestProperty("X-Goog-Api-Key", apiKey)
            connectTimeout = 15_000
            readTimeout = 15_000
        }
        val body = conn.getInputStream().use { it.readBytes().toString(StandardCharsets.UTF_8) }
        val arr = JSONObject(body).optJSONArray("flashstationBuild") ?: JSONArray()
        (arr.length() - 1 downTo 0).mapNotNull { i ->
            arr.optJSONObject(i)?.let { parseBuild(it, d) }
        }
    } catch (e: Exception) {
        Log.w(TAG, "FlashStation query failed for ${d.product}: ${e.message}")
        emptyList()
    }

    private fun parseBuild(b: JSONObject, d: PifDevice): CandidateBuild? {
        val meta = b.optJSONObject("previewMetadata") ?: return null
        val rc = b.optString("releaseCandidateName")
        val bid = b.optString("buildId")
        if (rc.isEmpty() || bid.isEmpty()) return null

        val isCanary = meta.optBoolean("canary", false)
        val trackId = meta.optString("id")
        val trackName = meta.optString("releaseTrackName")
        val trackVer = meta.optString("releaseTrackVersionName")
        val release = when {
            isCanary -> "CANARY"
            rc.startsWith("DP2", ignoreCase = true) || trackId.startsWith("daifuku", ignoreCase = true) -> "DEV"
            else -> Regex("""Android\s+(\d+)""").find(trackName)?.groupValues?.get(1) ?: "17"
        }
        return CandidateBuild(
            model = d.model,
            product = d.product,
            device = d.device,
            id = rc,
            incremental = bid,
            release = release,
            trackId = trackId,
            trackName = listOf(trackName, trackVer).filter { it.isNotEmpty() }
                .joinToString(" · ").ifEmpty { trackId },
            factoryImageUrl = b.optString("factoryImageDownloadUrl"),
            isCanary = isCanary,
            isActive = meta.optBoolean("active", true)
        )
    }

    private fun fetchOtaMetadata(otaUrl: String): Pair<String, String>? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(otaUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Range", "bytes=0-${OTA_HEADER_BYTES - 1}")
            }
            val bytes = conn.inputStream.use { input ->
                val buf = ByteArray(OTA_HEADER_BYTES)
                var total = 0
                while (total < buf.size) {
                    val n = input.read(buf, total, buf.size - total)
                    if (n <= 0) break
                    total += n
                }
                buf.copyOf(total)
            }
            val text = String(bytes, StandardCharsets.ISO_8859_1)
            val fp = Regex("""(?m)^post-build=(.+)$""").find(text)?.groupValues?.get(1)?.trim()
                ?: return null
            val patch = Regex("""(?m)^(?:post-)?security-patch-level=(.+)$""")
                .find(text)?.groupValues?.get(1)?.trim()
                ?: return null
            if (FINGERPRINT_FORMAT_REGEX.matches(fp)) fp to patch else null
        } catch (e: Exception) {
            Log.w(TAG, "OTA header read failed: ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun securityPatchFor(b: CandidateBuild): String {
        val month = derivePatchMonth(b) ?: return LocalDate.now().withDayOfMonth(5).toString()
        return runCatching {
            val html = fetchText(PIXEL_BULLETIN_URL)
            Regex("""<td>($month-\d{2})</td>""").find(html)?.groupValues?.get(1)
        }.getOrNull() ?: "$month-05"
    }

    private fun derivePatchMonth(b: CandidateBuild): String? {
        Regex("""canary-(\d{4})(\d{2})""").find(b.trackId)?.let { m ->
            return "${m.groupValues[1]}-${m.groupValues[2]}"
        }
        Regex("""\.(\d{2})(\d{2})\d{2}\.""").find(b.id)?.let { m ->
            return "20${m.groupValues[1]}-${m.groupValues[2]}"
        }
        return null
    }

    private fun isCacheFresh(context: Context): Boolean {
        val ts = Settings.Secure.getLong(context.contentResolver, PifKeys.CACHE_TIMESTAMP, 0L)
        val age = System.currentTimeMillis() - ts
        return age in 0 until CACHE_TTL_MS
    }

    private fun readCache(context: Context): PifCatalog? {
        val raw = Settings.Secure.getString(context.contentResolver, PifKeys.CACHE) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val arr = json.optJSONArray("devices") ?: JSONArray()
            val devices = (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let {
                    PifDevice(it.optString("model"), it.optString("product"), it.optString("device"))
                }
            }
            val otaObj = json.optJSONObject("ota")
            val ota = otaObj?.let { o -> o.keys().asSequence().associateWith { o.optString(it) } }
                ?: emptyMap()
            PifCatalog(devices, ota)
        }.getOrNull()
    }

    private fun writeCache(context: Context, catalog: PifCatalog) {
        val json = JSONObject().apply {
            put("devices", JSONArray().apply {
                catalog.devices.forEach {
                    put(JSONObject().put("model", it.model).put("product", it.product).put("device", it.device))
                }
            })
            put("ota", JSONObject(catalog.otaUrls))
        }
        Settings.Secure.putString(context.contentResolver, PifKeys.CACHE, json.toString())
        Settings.Secure.putLong(context.contentResolver, PifKeys.CACHE_TIMESTAMP, System.currentTimeMillis())
    }
}

private fun extractApiKey(html: String): String? {
    val cfg = Regex("""data-client-config="([^"]*)"""").find(html)?.groupValues?.get(1)
    return cfg?.let { API_KEY_REGEX.find(it)?.value } ?: API_KEY_REGEX.find(html)?.value
}

private fun parseBuildDate(source: String?): LocalDate? {
    val s = source ?: return null
    val m = BUILD_DATE_REGEX.find(s) ?: return null
    return runCatching {
        LocalDate.of(
            2000 + m.groupValues[1].toInt(),
            m.groupValues[2].toInt(),
            m.groupValues[3].toInt()
        )
    }.getOrNull()
}

private fun fetchFactoryImageReleaseDate(url: String): LocalDate? {
    if (url.isBlank()) return null
    var conn: HttpURLConnection? = null
    return try {
        conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        val lastMod = conn.getHeaderField("Last-Modified") ?: return null
        ZonedDateTime.parse(lastMod, DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDate()
    } catch (e: Exception) {
        null
    } finally {
        conn?.disconnect()
    }
}

private fun resolveInitialSdk(device: String, model: String): String = when (device) {
    "oriole", "raven" -> "31"
    "bluejay" -> "32"
    "panther", "cheetah", "lynx", "felix", "tangorpro" -> "33"
    "shiba", "husky", "akita", "tokay", "caiman", "komodo", "comet" -> "34"
    "tegu", "stallion" -> "35"
    "frankel", "blazer", "mustang", "rango" -> "36"
    "cubs", "grizzly", "kodiak", "yogi", "formosan" -> "37"
    "galago", "sasquatch", "silverback", "capuchin" -> "38"
    else -> {
        val gen = Regex("""Pixel\s+(\d+)""").find(model)?.groupValues?.get(1)?.toIntOrNull()
        if (gen != null && gen >= 10) (26 + gen).toString() else "32"
    }
}

private fun parseReleaseDate(data: Map<String, String>): LocalDate? {
    val explicit = data["RELEASE_DATE"]?.let { raw ->
        runCatching { LocalDate.parse(raw.trim()) }.getOrNull()
    }
    return explicit ?: parseBuildDate(data["ID"] ?: data["FINGERPRINT"])
}

private fun canaryProgress(data: Map<String, String>): Float? {
    val fp = data["FINGERPRINT"] ?: return null
    if (!fp.contains(":CANARY/", ignoreCase = true)) return null
    val release = parseReleaseDate(data) ?: return null
    val elapsed = ChronoUnit.DAYS.between(release, LocalDate.now()).coerceAtLeast(0)
    return (elapsed.toFloat() / CANARY_EXPIRY_DAYS.toFloat()).coerceIn(0f, 1f)
}

private fun freshnessLines(context: Context, data: Map<String, String>): List<FreshnessLine> {
    val fp = data["FINGERPRINT"] ?: return emptyList()
    val lines = mutableListOf<FreshnessLine>()
    val today = LocalDate.now()
    val isCanary = fp.contains(":CANARY/", ignoreCase = true)
    val release = parseReleaseDate(data)

    if (release != null) {
        if (isCanary) {
            lines += FreshnessLine(
                context.getString(R.string.spoof_pif_freshness_released, release.toString()),
                warning = false, expired = false
            )
            val expiry = data["ESTIMATED_EXPIRY"]
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: release.plusDays(CANARY_EXPIRY_DAYS)
            val left = ChronoUnit.DAYS.between(today, expiry)
            lines += if (left < 0) {
                FreshnessLine(
                    context.getString(R.string.spoof_pif_freshness_expired, -left),
                    warning = true, expired = true
                )
            } else {
                FreshnessLine(
                    context.getString(R.string.spoof_pif_freshness_expires, expiry.toString(), left),
                    warning = left < 7, expired = false
                )
            }
        } else {
            lines += FreshnessLine(
                context.getString(R.string.spoof_pif_beta_release, release.toString()),
                warning = false, expired = false
            )
        }
    }

    data["SECURITY_PATCH"]?.let { patch ->
        runCatching { LocalDate.parse(patch) }.getOrNull()?.let { patchDate ->
            val age = ChronoUnit.DAYS.between(patchDate, today).coerceAtLeast(0)
            lines += FreshnessLine(
                context.getString(R.string.spoof_pif_freshness_patch, patch, age),
                warning = false, expired = false
            )
        }
    }
    return lines
}

private fun advancedFlagStrings(key: String): Pair<Int, Int> = when (key) {
    PifKeys.SPOOF_BUILD -> R.string.spoof_pif_flag_build_title to R.string.spoof_pif_flag_build_summary
    PifKeys.SPOOF_PROPS -> R.string.spoof_pif_flag_props_title to R.string.spoof_pif_flag_props_summary
    PifKeys.SPOOF_PROVIDER -> R.string.spoof_pif_flag_provider_title to R.string.spoof_pif_flag_provider_summary
    PifKeys.SPOOF_SIGNATURE -> R.string.spoof_pif_flag_signature_title to R.string.spoof_pif_flag_signature_summary
    PifKeys.SPOOF_VENDING_BUILD -> R.string.spoof_pif_flag_vending_build_title to R.string.spoof_pif_flag_vending_build_summary
    PifKeys.SPOOF_VENDING_SDK -> R.string.spoof_pif_flag_vending_sdk_title to R.string.spoof_pif_flag_vending_sdk_summary
    else -> R.string.spoof_pif_unknown to R.string.spoof_pif_unknown
}

@Composable
fun PlayIntegrityFixScreen(reloadKey: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeConfig by remember { mutableStateOf(PlayIntegrityFix.readConfig(context)) }
    var isSpoofPhotos by remember { mutableStateOf(PlayIntegrityFix.isPhotosSpoofed(context)) }
    var series by remember {
        mutableStateOf(PixelSeries.fromId(Settings.Secure.getString(context.contentResolver, PifKeys.PREF_SERIES)))
    }
    var device by remember {
        mutableStateOf(Settings.Secure.getString(context.contentResolver, PifKeys.PREF_DEVICE).orEmpty())
    }
    var channel by remember {
        mutableStateOf(PifChannel.fromId(Settings.Secure.getString(context.contentResolver, PifKeys.PREF_CHANNEL)))
    }

    var catalog by remember { mutableStateOf<PifCatalog?>(null) }
    var catalogLoading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf("") }
    var showDevices by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(reloadKey) {
        activeConfig = PlayIntegrityFix.readConfig(context)
        isSpoofPhotos = PlayIntegrityFix.isPhotosSpoofed(context)
    }

    val hasConfig = activeConfig.keys.any {
        it != PifKeys.DEBUG && it != PifKeys.VERBOSE_LOGS && !it.startsWith("spoof")
    }
    val freshness = remember(activeConfig) { freshnessLines(context, activeConfig) }
    val expired = freshness.any { it.expired }
    val progress = remember(activeConfig) { canaryProgress(activeConfig) }

    fun toast(msg: String, long: Boolean = false) {
        Toast.makeText(context, msg, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    fun savePref(key: String, value: String) {
        Settings.Secure.putString(context.contentResolver, key, value)
    }

    fun refresh() {
        activeConfig = PlayIntegrityFix.readConfig(context)
        isSpoofPhotos = PlayIntegrityFix.isPhotosSpoofed(context)
    }

    fun loadCatalog(force: Boolean) {
        if (catalogLoading) return
        scope.launch {
            catalogLoading = true
            runCatching {
                withContext(Dispatchers.IO) { PifFetcher.loadCatalog(context, force) }
            }.onSuccess { catalog = it }
                .onFailure { toast(it.message.orEmpty(), long = true) }
            catalogLoading = false
        }
    }

    fun openDevicePicker() {
        showDevices = true
        if (catalog == null) loadCatalog(force = false)
    }

    fun fetchPif() {
        if (busy) return
        scope.launch {
            busy = true
            busyLabel = context.getString(R.string.spoof_pif_fetching)
            try {
                val cat = catalog ?: withContext(Dispatchers.IO) {
                    PifFetcher.loadCatalog(context, false)
                }.also { catalog = it }

                val result = withContext(Dispatchers.IO) {
                    PifFetcher.fetchPif(context, cat, series, channel, device)
                }
                when (result) {
                    is PifFetcher.PifResult.Success -> {
                        withContext(Dispatchers.IO) { PlayIntegrityFix.applyFetched(context, result.json) }
                        toast(context.getString(R.string.spoof_pif_fetched_model, result.model))
                        refresh()
                    }
                    is PifFetcher.PifResult.Error -> toast(result.message, long = true)
                }
            } catch (e: Exception) {
                Log.e(TAG, "PIF fetch failed", e)
                toast(context.getString(R.string.spoof_pif_error_fetch_failed, e.message.orEmpty()), long = true)
            } finally {
                busy = false
            }
        }
    }

    fun toggleFlag(key: String, value: Boolean) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { PlayIntegrityFix.updateConfig(context, key, value.toString()) }
            }.onFailure { toast(it.message.orEmpty(), long = true) }
            refresh()
        }
    }

    fun resetFlags() {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { PlayIntegrityFix.resetAdvancedFlags(context) }
            }.onSuccess { toast(context.getString(R.string.spoof_pif_reset_done)) }
                .onFailure { toast(it.message.orEmpty(), long = true) }
            refresh()
        }
    }

    fun copyValue(key: String, value: String) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(key, value))
        toast(context.getString(R.string.spoof_pif_copied, key))
    }

    val targetLabel = if (device.isNotEmpty()) DEVICE_MODEL_MAP[device] ?: device else series.label

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
    ) {
        item {
            HeaderCard(
                title = stringResource(R.string.spoof_pif_title),
                subtitle = if (!hasConfig) {
                    stringResource(R.string.spoof_pif_no_config)
                } else {
                    listOfNotNull(
                        activeConfig["MODEL"],
                        activeConfig["DEVICE"]?.let { "($it)" }
                    ).joinToString(" ").ifEmpty { stringResource(R.string.spoof_pif_active) }
                },
                lines = freshness,
                expired = expired,
                progress = progress,
                onInfo = if (hasConfig) ({ showDetails = true }) else null
            )
        }

        item { SectionTitle(stringResource(R.string.spoof_pif_section_fetch)) }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.spoof_pif_channel_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        PifChannel.entries.forEachIndexed { index, ch ->
                            SegmentedButton(
                                selected = channel == ch,
                                onClick = {
                                    channel = ch
                                    savePref(PifKeys.PREF_CHANNEL, ch.id)
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = PifChannel.entries.size
                                ),
                                enabled = !busy,
                                label = { Text(ch.label) }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.spoof_pif_series_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PixelSeries.entries.forEach { s ->
                            FilterChip(
                                selected = series == s,
                                onClick = {
                                    series = s
                                    savePref(PifKeys.PREF_SERIES, s.id)
                                    if (device.isNotEmpty() && !s.matches(device)) {
                                        device = ""
                                        savePref(PifKeys.PREF_DEVICE, "")
                                    }
                                },
                                enabled = !busy,
                                label = { Text(s.badge) }
                            )
                        }
                    }

                    PrefItem(
                        title = stringResource(R.string.spoof_pif_device_label),
                        summary = if (device.isEmpty()) {
                            stringResource(R.string.spoof_pif_device_any, series.label)
                        } else {
                            "${DEVICE_MODEL_MAP[device] ?: device} ($device)"
                        },
                        icon = Icons.Default.Fingerprint,
                        enabled = !busy,
                        onClick = { openDevicePicker() }
                    )

                    Button(
                        onClick = { fetchPif() },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(busyLabel)
                        } else {
                            Icon(Icons.Default.CloudDownload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.spoof_pif_fetch_button, targetLabel))
                        }
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.spoof_pif_options_category)) }

        item {
            PrefItem(
                title = stringResource(R.string.spoof_pif_photos_title),
                summary = stringResource(R.string.spoof_pif_photos_summary),
                icon = Icons.Default.Image,
                highlight = isSpoofPhotos,
                enabled = !busy,
                trailing = {
                    SwitchWithCheck(checked = isSpoofPhotos, enabled = !busy, onCheckedChange = null)
                },
                onClick = {
                    PlayIntegrityFix.setPhotosSpoofed(context, !isSpoofPhotos)
                    refresh()
                }
            )
        }

        if (hasConfig) {
            val onCount = PlayIntegrityFix.ADVANCED_FLAGS.keys
                .count { PlayIntegrityFix.isFlagOn(activeConfig, it) }

            item {
                PrefItem(
                    title = stringResource(R.string.spoof_pif_advanced),
                    summary = stringResource(
                        R.string.spoof_pif_advanced_count,
                        onCount,
                        PlayIntegrityFix.ADVANCED_FLAGS.size
                    ),
                    icon = Icons.Default.Tune,
                    enabled = !busy,
                    trailing = {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            modifier = Modifier.rotate(if (advancedExpanded) 180f else 0f)
                        )
                    },
                    onClick = { advancedExpanded = !advancedExpanded }
                )
            }

            item {
                AnimatedVisibility(visible = advancedExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayIntegrityFix.ADVANCED_FLAGS.keys.forEach { key ->
                            val on = PlayIntegrityFix.isFlagOn(activeConfig, key)
                            val (titleRes, summaryRes) = advancedFlagStrings(key)
                            val rowEnabled = !busy &&
                                !(key == PifKeys.SPOOF_VENDING_SDK &&
                                    PlayIntegrityFix.isFlagOn(activeConfig, PifKeys.SPOOF_VENDING_BUILD))

                            PrefItem(
                                title = stringResource(titleRes),
                                summary = stringResource(summaryRes),
                                highlight = on,
                                enabled = rowEnabled,
                                trailing = {
                                    SwitchWithCheck(checked = on, enabled = rowEnabled, onCheckedChange = null)
                                },
                                onClick = { toggleFlag(key, !on) }
                            )
                        }

                        PrefItem(
                            title = stringResource(R.string.spoof_pif_reset_defaults),
                            summary = stringResource(R.string.spoof_pif_reset_defaults_summary),
                            icon = Icons.Default.Refresh,
                            enabled = !busy,
                            onClick = { resetFlags() }
                        )
                    }
                }
            }
        }
    }

    if (showDevices) {
        Sheet(
            title = stringResource(R.string.spoof_pif_select_device),
            onDismiss = { showDevices = false },
            trailing = {
                IconButton(onClick = { loadCatalog(force = true) }, enabled = !catalogLoading) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.spoof_pif_device_refresh)
                    )
                }
            }
        ) {
            val list = catalog?.devices.orEmpty().filter { series.matches(it.device) }

            if (catalogLoading) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
                        Text(
                            text = stringResource(R.string.spoof_pif_catalog_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            item {
                DeviceRow(
                    title = stringResource(R.string.spoof_pif_device_any, series.label),
                    subtitle = stringResource(R.string.spoof_pif_device_random_hint),
                    selected = device.isEmpty(),
                    onClick = {
                        device = ""
                        savePref(PifKeys.PREF_DEVICE, "")
                        showDevices = false
                    }
                )
            }

            items(list) { d ->
                DeviceRow(
                    title = d.model,
                    subtitle = "${d.device} · Launch SDK ${resolveInitialSdk(d.device, d.model)}",
                    selected = device == d.device,
                    onClick = {
                        device = d.device
                        savePref(PifKeys.PREF_DEVICE, d.device)
                        showDevices = false
                    }
                )
            }

            if (!catalogLoading && list.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.spoof_pif_no_canary_devices),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }

    if (showDetails) {
        Sheet(
            title = stringResource(R.string.spoof_pif_config_details),
            onDismiss = { showDetails = false }
        ) {
            val important = listOf(
                "MANUFACTURER", "MODEL", "PRODUCT", "DEVICE",
                "FINGERPRINT", "SECURITY_PATCH", "DEVICE_INITIAL_SDK_INT"
            )
            val keys = activeConfig.keys
                .filter { !it.startsWith("spoof") && it != PifKeys.DEBUG && it != PifKeys.VERBOSE_LOGS }
                .sortedBy { k -> important.indexOf(k).let { if (it < 0) 99 else it } }

            items(keys) { key ->
                val value = activeConfig[key].orEmpty()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { copyValue(key, value) }
                        .padding(horizontal = 24.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = key,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderCard(
    title: String,
    subtitle: String,
    lines: List<FreshnessLine>,
    expired: Boolean,
    progress: Float?,
    onInfo: (() -> Unit)?
) {
    val accent = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val onAccent = if (expired) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onInfo != null) {
                    IconButton(onClick = onInfo) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = stringResource(R.string.spoof_pif_config_details),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (lines.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                lines.forEach { line ->
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (line.warning) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            if (progress != null) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 2.dp)
    )
}

@Composable
private fun PrefItem(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    highlight: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.4f
    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        color = if (highlight) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
                )
                if (summary != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun SwitchWithCheck(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: ((Boolean) -> Unit)? = null
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else null
    )
}

@Composable
private fun DeviceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.85f
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                trailing?.invoke()
            }
            LazyColumn(Modifier.weight(1f, fill = false), content = content)
        }
    }
}
