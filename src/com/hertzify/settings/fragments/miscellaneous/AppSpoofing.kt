@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hertzify.settings.fragments.miscellaneous

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.lifecycleScope
import com.android.internal.logging.nano.MetricsProto
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settingslib.spa.framework.theme.SettingsTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

private const val TAG = "AppSpoofing"
private const val MAX_IMPORT_BYTES = 512 * 1024
private const val ICON_PX = 96
private const val MENU_IMPORT = 1
private const val MENU_EXPORT = 2

private val ItemShape = RoundedCornerShape(20.dp)
private val ButtonShape = RoundedCornerShape(16.dp)

private const val MODEL = AppSpoofConstants.FIELD_MODEL
private const val MANUFACTURER = AppSpoofConstants.FIELD_MANUFACTURER

private object AppKeys {
    const val CONFIG = "spoof_appprops_config"
    const val USER_PRESETS = "app_spoofing_user_presets"
}

data class AppConfig(val packageName: String, val props: Map<String, String>)

data class DeviceProfile(
    val name: String,
    val props: Map<String, String>,
    val isCustom: Boolean = false
) {
    val summary: String get() = summaryOf(props)
}

data class SpoofState(
    val enabled: Boolean = false,
    val apps: List<AppConfig> = emptyList(),
    val customProfiles: List<DeviceProfile> = emptyList(),
)

object AppSpoofConstants {
    const val FIELD_MODEL = "MODEL"
    const val FIELD_MANUFACTURER = "MANUFACTURER"

    val DEFAULT_PROFILES = listOf(
        DeviceProfile("ROG Phone 8 Pro", mapOf(FIELD_MODEL to "ASUS_AI2401_A", FIELD_MANUFACTURER to "asus")),
        DeviceProfile("Galaxy S24 Ultra", mapOf(FIELD_MODEL to "SM-S928B", FIELD_MANUFACTURER to "samsung")),
        DeviceProfile("Xiaomi 13 Pro", mapOf(FIELD_MODEL to "2210132C", FIELD_MANUFACTURER to "Xiaomi")),
        DeviceProfile("OnePlus 9 Pro", mapOf(FIELD_MODEL to "LE2101", FIELD_MANUFACTURER to "OnePlus")),
        DeviceProfile("Black Shark 4", mapOf(FIELD_MODEL to "2SM-X706B", FIELD_MANUFACTURER to "blackshark")),
        DeviceProfile("Lenovo Y700", mapOf(FIELD_MODEL to "Lenovo TB-9707F", FIELD_MANUFACTURER to "Lenovo"))
    )

    val EXCLUDED_SUFFIXES = listOf(
        ".auto_generated", ".appsearch", ".backup", ".carrier",
        ".cellbroadcast", ".cts", ".federated", ".ims", ".overlay",
        ".qti", ".qualcomm", ".resources", ".systemui.clocks",
        ".systemui.plugin", ".theme", ".iconpack"
    )

    val CORE_KEYS = setOf(FIELD_MODEL, FIELD_MANUFACTURER)
}

private data class AppPickerEntry(val info: ApplicationInfo, val label: String, val isSystem: Boolean) {
    val packageName: String get() = info.packageName
}

private fun summaryOf(props: Map<String, String>): String =
    "${props[MANUFACTURER].orEmpty()} ${props[MODEL].orEmpty()}".trim()

private fun requireProps(context: Context, label: String, props: Map<String, String>) {
    require(!props[MANUFACTURER].isNullOrBlank() && !props[MODEL].isNullOrBlank()) {
        context.getString(R.string.spoof_ap_error_missing_fields, label)
    }
}

private fun JSONObject.toStringMap(): Map<String, String> =
    keys().asSequence().associateWith { optString(it) }

private fun parseApps(obj: JSONObject?): List<AppConfig> {
    if (obj == null) return emptyList()
    return obj.keys().asSequence().map { pkg ->
        AppConfig(pkg, obj.getJSONObject(pkg).toStringMap())
    }.toList()
}

private fun parseProfiles(arr: JSONArray?): List<DeviceProfile> {
    if (arr == null) return emptyList()
    return List(arr.length()) { i ->
        val item = arr.getJSONObject(i)
        DeviceProfile(item.getString("name"), item.getJSONObject("props").toStringMap(), isCustom = true)
    }
}

private fun encodeApps(apps: List<AppConfig>): JSONObject =
    JSONObject().also { obj -> apps.forEach { obj.put(it.packageName, JSONObject(it.props)) } }

private fun encodeProfiles(profiles: List<DeviceProfile>): JSONArray =
    JSONArray().also { arr ->
        profiles.filter { it.isCustom }.forEach {
            arr.put(JSONObject().put("name", it.name).put("props", JSONObject(it.props)))
        }
    }

private fun decodeImport(context: Context, text: String, installed: Set<String>): SpoofState {
    val trimmed = text.trim()
    require(trimmed.isNotEmpty()) { context.getString(R.string.spoof_ap_import_empty) }

    val json = JSONObject(trimmed)
    val apps = parseApps(json.optJSONObject("apps"))
    val profiles = parseProfiles(json.optJSONArray("profiles"))
    require(apps.isNotEmpty() || profiles.isNotEmpty()) {
        context.getString(R.string.spoof_ap_import_empty)
    }

    apps.forEach { requireProps(context, it.packageName, it.props) }
    profiles.forEach { requireProps(context, it.name, it.props) }

    val builtinNames = AppSpoofConstants.DEFAULT_PROFILES.mapTo(HashSet()) { it.name }
    return SpoofState(
        enabled = json.optBoolean("enabled", false),
        apps = apps.filter { it.packageName in installed },
        customProfiles = profiles.filterNot { it.name in builtinNames }.distinctBy { it.name }
    )
}

class AppSpoofController(context: Context) {

    private val resolver = context.applicationContext.contentResolver
    private val lock = Mutex()

    private fun readFromSettings(): SpoofState {
        val raw = Settings.Secure.getString(resolver, AppKeys.CONFIG)
        val (enabled, apps) = if (raw.isNullOrBlank()) {
            false to emptyList()
        } else {
            val json = JSONObject(raw)
            json.optBoolean("enabled", false) to parseApps(json.optJSONObject("apps"))
        }
        val presets = Settings.Secure.getString(resolver, AppKeys.USER_PRESETS)
        val profiles = if (presets.isNullOrBlank()) emptyList() else parseProfiles(JSONArray(presets))
        return SpoofState(enabled, apps, profiles)
    }

    private fun writeToSettings(state: SpoofState) {
        Settings.Secure.putString(
            resolver,
            AppKeys.CONFIG,
            JSONObject().put("enabled", state.enabled).put("apps", encodeApps(state.apps)).toString(2)
        )
        Settings.Secure.putString(
            resolver,
            AppKeys.USER_PRESETS,
            encodeProfiles(state.customProfiles).toString()
        )
    }

    suspend fun load(): SpoofState = lock.withLock {
        withContext(Dispatchers.IO) { readFromSettings() }
    }

    suspend fun mutate(transform: (SpoofState) -> SpoofState): SpoofState = lock.withLock {
        withContext(Dispatchers.IO) {
            transform(readFromSettings()).also { writeToSettings(it) }
        }
    }

    suspend fun exportJson(): String = lock.withLock {
        withContext(Dispatchers.IO) {
            val state = readFromSettings()
            JSONObject()
                .put("enabled", state.enabled)
                .put("apps", encodeApps(state.apps))
                .put("profiles", encodeProfiles(state.customProfiles))
                .toString(2)
        }
    }
}

class AppSpoofing : SettingsPreferenceFragment() {

    private val controller by lazy { AppSpoofController(requireContext()) }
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
        requireActivity().title = getString(R.string.spoof_ap_title)
        setHasOptionsMenu(true)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        menu.add(0, MENU_IMPORT, 0, R.string.spoof_ap_import)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.add(0, MENU_EXPORT, 1, R.string.spoof_ap_export)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        MENU_IMPORT -> {
            importLauncher.launch(arrayOf("application/json", "*/*"))
            true
        }
        MENU_EXPORT -> {
            exportLauncher.launch("app_spoofing.json")
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private fun confirmImport(uri: Uri) {
        android.app.AlertDialog.Builder(requireContext())
            .setTitle(R.string.spoof_ap_import)
            .setMessage(R.string.spoof_ap_import_confirm)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.spoof_ap_import) { _, _ -> performImport(uri) }
            .show()
    }

    private fun performImport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            try {
                val text = withContext(Dispatchers.IO) { context.readTextLimited(uri, MAX_IMPORT_BYTES) }
                val installed = withContext(Dispatchers.IO) { context.installedPackageNames() }
                val imported = withContext(Dispatchers.IO) { decodeImport(context, text, installed) }

                controller.mutate { current ->
                    val importedNames = imported.customProfiles.mapTo(HashSet()) { it.name }
                    SpoofState(
                        enabled = imported.enabled,
                        apps = imported.apps,
                        customProfiles = current.customProfiles.filterNot { it.name in importedNames } +
                            imported.customProfiles
                    )
                }
                if (isAdded) {
                    context.showToast(context.getString(R.string.spoof_ap_import_success))
                    reloadTrigger.value += 1
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "import failed", e)
                if (isAdded) {
                    context.showToast(
                        context.getString(R.string.spoof_ap_import_failed) + ": " + e.message
                    )
                }
            }
        }
    }

    private fun performExport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val ok = try {
                val text = controller.exportJson()
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri, "wt")
                        ?: error("Unable to open destination")
                    output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "export failed", e)
                false
            }
            if (isAdded) {
                context.toast(
                    if (ok) R.string.spoof_ap_export_success else R.string.spoof_ap_export_failed
                )
            }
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
                AppSpoofingMainScreen(
                    controller = controller,
                    pm = requireContext().packageManager,
                    reloadKey = reloadTrigger.value
                )
            }
        }
    }
}

private fun Context.toast(@StringRes id: Int) {
    Toast.makeText(this, getString(id), Toast.LENGTH_SHORT).show()
}

private fun Context.showToast(message: CharSequence?) {
    Toast.makeText(this, message ?: getString(R.string.spoof_ap_save_failed), Toast.LENGTH_SHORT).show()
}

private fun Context.installedPackageNames(): Set<String> =
    packageManager.getInstalledPackages(0).mapTo(HashSet()) { it.packageName }

private fun Context.readTextLimited(uri: Uri, maxBytes: Int): String {
    val input = contentResolver.openInputStream(uri)
        ?: error(getString(R.string.spoof_ap_error_unreadable))
    return input.use { stream ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            if (out.size() + n > maxBytes) {
                throw IllegalArgumentException(getString(R.string.spoof_ap_error_file_too_large))
            }
            out.write(buf, 0, n)
        }
        out.toByteArray().toString(Charsets.UTF_8)
    }
}

private fun loadInstalledApps(pm: PackageManager): List<AppPickerEntry> =
    pm.getInstalledApplications(PackageManager.GET_META_DATA)
        .asSequence()
        .filter { app -> AppSpoofConstants.EXCLUDED_SUFFIXES.none { app.packageName.endsWith(it) } }
        .map { app ->
            AppPickerEntry(app, app.loadLabel(pm).toString(), (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0)
        }
        .toList()

@Stable
private class PropsForm(props: Map<String, String> = emptyMap()) {
    var manufacturer by mutableStateOf("")
    var model by mutableStateOf("")
    val extras = mutableStateListOf<Pair<String, String>>()

    init {
        load(props)
    }

    fun load(props: Map<String, String>) {
        applyCore(props)
        extras.clear()
        props.forEach { (k, v) -> if (k !in AppSpoofConstants.CORE_KEYS) extras.add(k to v) }
    }

    fun applyCore(props: Map<String, String>) {
        manufacturer = props[MANUFACTURER].orEmpty()
        model = props[MODEL].orEmpty()
    }

    fun build(context: Context): Result<Map<String, String>> {
        val m = manufacturer.trim()
        val md = model.trim()
        if (m.isEmpty() || md.isEmpty()) {
            return Result.failure(IllegalArgumentException(context.getString(R.string.spoof_ap_required)))
        }
        val out = linkedMapOf(MANUFACTURER to m, MODEL to md)
        for ((rawKey, rawValue) in extras) {
            val key = rawKey.trim()
            val value = rawValue.trim()
            when {
                key.isEmpty() -> return Result.failure(
                    IllegalArgumentException(context.getString(R.string.spoof_ap_error_empty_key))
                )
                key in AppSpoofConstants.CORE_KEYS -> return Result.failure(
                    IllegalArgumentException(context.getString(R.string.spoof_ap_error_reserved_key, key))
                )
                key in out -> return Result.failure(
                    IllegalArgumentException(context.getString(R.string.spoof_ap_error_duplicate_key, key))
                )
                value.isEmpty() -> return Result.failure(
                    IllegalArgumentException(context.getString(R.string.spoof_ap_error_empty_value))
                )
            }
            out[key] = value
        }
        return Result.success(out)
    }
}

@Composable
fun AppSpoofingMainScreen(controller: AppSpoofController, pm: PackageManager, reloadKey: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf(SpoofState()) }
    var installedApps by remember { mutableStateOf<List<AppPickerEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var query by rememberSaveable { mutableStateOf("") }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    var showConfiguredOnly by rememberSaveable { mutableStateOf(false) }
    var expandedPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var showProfileManager by rememberSaveable { mutableStateOf(false) }

    val profiles = remember(state.customProfiles) {
        AppSpoofConstants.DEFAULT_PROFILES + state.customProfiles
    }
    val configMap = remember(state.apps) { state.apps.associateBy { it.packageName } }

    fun update(transform: (SpoofState) -> SpoofState) {
        scope.launch {
            try {
                state = controller.mutate(transform)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "save failed", e)
                context.toast(R.string.spoof_ap_save_failed)
            }
        }
    }

    LaunchedEffect(reloadKey) {
        isLoading = true
        try {
            val (apps, installedNames) = withContext(Dispatchers.IO) {
                loadInstalledApps(pm) to context.installedPackageNames()
            }
            installedApps = apps
            val loaded = controller.load()
            val cleaned = loaded.apps.filter { it.packageName in installedNames }
            state = if (cleaned.size != loaded.apps.size) {
                controller.mutate { it.copy(apps = cleaned) }
            } else {
                loaded
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "load failed", e)
            context.toast(R.string.spoof_ap_load_failed)
        } finally {
            isLoading = false
        }
    }

    val filteredApps = remember(query, showSystem, showConfiguredOnly, installedApps, configMap) {
        installedApps.asSequence()
            .filter { app ->
                val configured = app.packageName in configMap
                (!showConfiguredOnly || configured) &&
                    (showSystem || !app.isSystem || configured) &&
                    (query.isEmpty() || app.label.contains(query, true) || app.packageName.contains(query, true))
            }
            .sortedWith(
                compareByDescending<AppPickerEntry> { it.packageName in configMap }
                    .thenBy { it.label.lowercase() }
            )
            .toList()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection()) // thêm dòng này
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            HeaderCard(
                summary = when {
                    !state.enabled -> stringResource(R.string.spoof_ap_disabled)
                    state.apps.isNotEmpty() -> stringResource(R.string.spoof_ap_configured_apps, state.apps.size)
                    else -> stringResource(R.string.spoof_ap_no_apps)
                },
                checked = state.enabled,
                onCheckedChange = { checked -> update { it.copy(enabled = checked) } }
            )
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.spoof_ap_search_apps)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.spoof_ap_clear))
                        }
                    }
                },
                singleLine = true,
                shape = ItemShape
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showConfiguredOnly,
                    onClick = { showConfiguredOnly = !showConfiguredOnly },
                    label = { Text(stringResource(R.string.spoof_ap_configured)) }
                )
                FilterChip(
                    selected = showSystem,
                    onClick = { showSystem = !showSystem },
                    label = { Text(stringResource(R.string.spoof_ap_system_apps)) }
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showProfileManager = true }) {
                    Text(stringResource(R.string.spoof_ap_manage_profiles_count, profiles.size))
                    Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (isLoading) {
            item {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else {
            items(filteredApps, key = { it.packageName }) { app ->
                AppSpoofItem(
                    app = app,
                    config = configMap[app.packageName],
                    expanded = expandedPackage == app.packageName,
                    profiles = profiles,
                    onExpandedChange = { expand ->
                        expandedPackage = when {
                            expand -> app.packageName
                            expandedPackage == app.packageName -> null
                            else -> expandedPackage
                        }
                    },
                    onSave = { props ->
                        update { s ->
                            s.copy(
                                apps = s.apps.filterNot { it.packageName == app.packageName } +
                                    listOfNotNull(props?.let { AppConfig(app.packageName, it) })
                            )
                        }
                    }
                )
            }
        }
    }

    if (showProfileManager) {
        ProfileManagerSheet(
            profiles = profiles,
            customProfiles = state.customProfiles,
            onDismiss = { showProfileManager = false },
            onSaveCustom = { newCustom -> update { it.copy(customProfiles = newCustom) } }
        )
    }
}

@Composable
private fun AppSpoofItem(
    app: AppPickerEntry,
    config: AppConfig?,
    expanded: Boolean,
    profiles: List<DeviceProfile>,
    onExpandedChange: (Boolean) -> Unit,
    onSave: (Map<String, String>?) -> Unit
) {
    val context = LocalContext.current
    val enabled = config != null
    val form = remember(config) { PropsForm(config?.props.orEmpty()) }
    var attempted by rememberSaveable(app.packageName) { mutableStateOf(false) }
    var showAdvanced by rememberSaveable(app.packageName) { mutableStateOf(false) }
    val summary = config?.let { summaryOf(it.props) }.orEmpty()

    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = ItemShape,
        color = if (enabled) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onExpandedChange(!expanded) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon(app)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (enabled) {
                            summary.ifEmpty { stringResource(R.string.spoof_ap_configured) }
                        } else {
                            app.packageName
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Checkbox(
                    checked = enabled,
                    onCheckedChange = { checked ->
                        if (checked) {
                            onExpandedChange(true)
                            form.build(context)
                                .onSuccess { onSave(it) }
                                .onFailure { attempted = true }
                        } else {
                            onSave(null)
                            onExpandedChange(false)
                        }
                    }
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    Text(
                        text = stringResource(R.string.spoof_ap_profile_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        profiles.forEach { profile ->
                            FilterChip(
                                selected = form.manufacturer == profile.props[MANUFACTURER] &&
                                    form.model == profile.props[MODEL],
                                onClick = { form.applyCore(profile.props) },
                                label = { Text(profile.name, maxLines = 1) }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    CoreFields(form = form, showError = attempted)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.spoof_ap_advanced_count, form.extras.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showAdvanced) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                            contentDescription = null
                        )
                    }
                    AnimatedVisibility(visible = showAdvanced) {
                        ExtraProps(form = form)
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                form.load(config?.props.orEmpty())
                                attempted = false
                                onExpandedChange(false)
                            },
                            modifier = Modifier.weight(1f),
                            shape = ButtonShape
                        ) {
                            Text(stringResource(android.R.string.cancel))
                        }
                        Button(
                            onClick = {
                                form.build(context)
                                    .onSuccess {
                                        onSave(it)
                                        onExpandedChange(false)
                                    }
                                    .onFailure {
                                        attempted = true
                                        context.showToast(it.message)
                                    }
                            },
                            modifier = Modifier.weight(1f),
                            shape = ButtonShape
                        ) {
                            Text(stringResource(R.string.spoof_ap_save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileManagerSheet(
    profiles: List<DeviceProfile>,
    customProfiles: List<DeviceProfile>,
    onDismiss: () -> Unit,
    onSaveCustom: (List<DeviceProfile>) -> Unit
) {
    val context = LocalContext.current
    val form = remember { PropsForm() }

    var editorOpen by remember { mutableStateOf(false) }
    var editOriginal by remember { mutableStateOf<String?>(null) }
    var editName by remember { mutableStateOf("") }
    var attempted by remember { mutableStateOf(false) }

    fun openEditor(profile: DeviceProfile?) {
        editOriginal = profile?.name
        editName = profile?.name.orEmpty()
        form.load(profile?.props.orEmpty())
        attempted = false
        editorOpen = true
    }

    fun saveEditor() {
        val name = editName.trim()
        if (name.isEmpty()) {
            attempted = true
            context.toast(R.string.spoof_ap_error_empty_name)
            return
        }
        if (AppSpoofConstants.DEFAULT_PROFILES.any { it.name == name }) {
            attempted = true
            context.toast(R.string.spoof_ap_error_builtin_name)
            return
        }
        val props = form.build(context).getOrElse {
            attempted = true
            context.showToast(it.message)
            return
        }
        val saved = DeviceProfile(name, props, isCustom = true)
        onSaveCustom(customProfiles.filterNot { it.name == name || it.name == editOriginal } + saved)
        editorOpen = false
        context.toast(R.string.spoof_ap_profile_saved)
    }

    Sheet(onDismiss = onDismiss, minHeight = 400.dp) {
        if (!editorOpen) {
            SheetTitle(stringResource(R.string.spoof_ap_manage_profiles))
            Text(
                text = stringResource(R.string.spoof_ap_manage_profiles_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            ProfileList(
                profiles = profiles,
                onClick = { profile ->
                    if (profile.isCustom) {
                        openEditor(profile)
                    } else {
                        context.toast(R.string.spoof_ap_cannot_edit_builtin)
                    }
                }
            ) { profile ->
                if (profile.isCustom) {
                    IconButton(onClick = { onSaveCustom(customProfiles.filterNot { it.name == profile.name }) }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.spoof_ap_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { openEditor(null) },
                modifier = Modifier.fillMaxWidth(),
                shape = ButtonShape
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.spoof_ap_add_profile))
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { editorOpen = false }) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = stringResource(R.string.spoof_ap_back)
                    )
                }
                Text(
                    text = stringResource(
                        if (editOriginal == null) R.string.spoof_ap_add_profile else R.string.spoof_ap_edit_profile
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
            ) {
                PropField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = stringResource(R.string.spoof_ap_profile_name),
                    hint = stringResource(R.string.spoof_ap_hint_profile_name),
                    isError = attempted && editName.isBlank(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                CoreFields(form = form, showError = attempted, showHints = true)
                ExtraProps(form = form)
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { editorOpen = false },
                    modifier = Modifier.weight(1f),
                    shape = ButtonShape
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
                Button(
                    onClick = ::saveEditor,
                    modifier = Modifier.weight(1f),
                    shape = ButtonShape
                ) {
                    Text(stringResource(R.string.spoof_ap_save))
                }
            }
        }
    }
}

@Composable
private fun AppIcon(app: AppPickerEntry) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                app.info.loadIcon(context.packageManager).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
            }.getOrNull()
        }
    }
    val modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
    bitmap?.let {
        Image(bitmap = it, contentDescription = null, modifier = modifier)
    } ?: Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
}

@Composable
private fun HeaderCard(summary: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.spoof_ap_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SwitchWithCheck(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun SwitchWithCheck(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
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
        } else {
            null
        }
    )
}

@Composable
private fun Sheet(
    onDismiss: () -> Unit,
    minHeight: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.85f
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight, max = maxHeight)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            content = content
        )
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 12.dp)
    )
}

@Composable
private fun ColumnScope.ProfileList(
    profiles: List<DeviceProfile>,
    onClick: (DeviceProfile) -> Unit,
    trailing: @Composable (DeviceProfile) -> Unit = {}
) {
    if (profiles.isEmpty()) {
        Text(
            text = stringResource(R.string.spoof_ap_no_profiles),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
        )
    } else {
        LazyColumn(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(profiles, key = { it.name }) { profile ->
                ProfileCard(profile, onClick = { onClick(profile) }) { trailing(profile) }
            }
        }
    }
}

@Composable
private fun ProfileCard(profile: DeviceProfile, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = ItemShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = profile.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            trailing()
        }
    }
}

@Composable
private fun CoreFields(form: PropsForm, showError: Boolean, showHints: Boolean = false) {
    Column(Modifier.fillMaxWidth()) {
        PropField(
            value = form.manufacturer,
            onValueChange = { form.manufacturer = it },
            label = stringResource(R.string.spoof_ap_key_manufacturer),
            hint = if (showHints) stringResource(R.string.spoof_ap_hint_manufacturer) else null,
            isError = showError && form.manufacturer.isBlank(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        PropField(
            value = form.model,
            onValueChange = { form.model = it },
            label = stringResource(R.string.spoof_ap_key_model),
            hint = if (showHints) stringResource(R.string.spoof_ap_hint_model) else null,
            isError = showError && form.model.isBlank(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ExtraProps(form: PropsForm) {
    Column(Modifier.fillMaxWidth()) {
        form.extras.forEachIndexed { index, (key, value) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PropField(
                    value = key,
                    onValueChange = { form.extras[index] = it to value },
                    label = stringResource(R.string.spoof_ap_key),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                PropField(
                    value = value,
                    onValueChange = { form.extras[index] = key to it },
                    label = stringResource(R.string.spoof_ap_value),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { form.extras.removeAt(index) }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.spoof_ap_remove)
                    )
                }
            }
        }
        TextButton(
            onClick = { form.extras.add("" to "") },
            modifier = Modifier.padding(top = 4.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.spoof_ap_add_prop))
        }
    }
}

@Composable
private fun PropField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    isError: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = { Text(label) },
        placeholder = { if (hint != null) Text(hint) },
        singleLine = true,
        isError = isError,
        shape = ItemShape
    )
}
