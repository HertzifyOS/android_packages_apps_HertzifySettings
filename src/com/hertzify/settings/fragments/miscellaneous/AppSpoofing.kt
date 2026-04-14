@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hertzify.settings.fragments.miscellaneous

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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

private const val TAG = "AppSpoofController"
private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000
private const val HTTP_TIMEOUT_MS = 8_000
private const val REMOTE_SYNC_URL =
    "https://raw.githubusercontent.com/HertzifyOS/OTA/refs/heads/main/data/appspoofing/app_spoof_presets.json"

private val ItemShape = RoundedCornerShape(20.dp)
private val ButtonShape = RoundedCornerShape(16.dp)

private object AppKeys {
    const val CONFIG = "spoof_appprops_config"
    const val USER_PRESETS = "app_spoofing_user_presets"
    const val PRESET_CACHE = "app_spoofing_preset_cache"
    const val PRESET_TIMESTAMP = "app_spoofing_preset_timestamp"
}

data class AppConfig(val packageName: String, val props: Map<String, String>)

data class DeviceProfile(val name: String, val props: Map<String, String>, val isCustom: Boolean = false) {
    val summary: String
        get() = "${props[AppSpoofConstants.FIELD_MANUFACTURER].orEmpty()} ${props[AppSpoofConstants.FIELD_MODEL].orEmpty()}".trim()
}

private data class AppPickerEntry(val info: ApplicationInfo, val label: String, val isSystem: Boolean) {
    val packageName: String get() = info.packageName
}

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

private fun JSONObject.toStringMap(): Map<String, String> =
    keys().asSequence().associateWith { optString(it) }

private fun JSONObject.toAppConfigs(): List<AppConfig> =
    keys().asSequence().map { AppConfig(it, getJSONObject(it).toStringMap()) }.toList()

private fun JSONObject.toProfile(custom: Boolean): DeviceProfile =
    DeviceProfile(getString("name"), getJSONObject("props").toStringMap(), custom)

private fun parseSpoofJson(text: String, defaultCustom: Boolean): Pair<List<AppConfig>, List<DeviceProfile>> =
    runCatching {
        val json = JSONObject(text)
        val apps = json.optJSONObject("apps")?.toAppConfigs().orEmpty()
        val profiles = json.optJSONArray("profiles")?.let { arr ->
            List(arr.length()) { i -> arr.getJSONObject(i).let { it.toProfile(it.optBoolean("isCustom", defaultCustom)) } }
        }.orEmpty()
        apps to profiles
    }.getOrDefault(emptyList<AppConfig>() to emptyList<DeviceProfile>())

private fun mergeProfiles(custom: List<DeviceProfile>, remote: List<DeviceProfile>): List<DeviceProfile> =
    (AppSpoofConstants.DEFAULT_PROFILES + remote + custom).distinctBy { it.name }

private fun loadInstalledApps(pm: PackageManager): List<AppPickerEntry> =
    pm.getInstalledApplications(PackageManager.GET_META_DATA)
        .asSequence()
        .filter { app -> AppSpoofConstants.EXCLUDED_SUFFIXES.none { app.packageName.endsWith(it) } }
        .map { app ->
            AppPickerEntry(app, app.loadLabel(pm).toString(), (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0)
        }
        .toList()

private fun Context.toast(@StringRes id: Int) =
    Toast.makeText(this, getString(id), Toast.LENGTH_SHORT).show()

class AppSpoofController(private val context: Context) {

    private val resolver = context.contentResolver

    private fun secure(key: String): String? = Settings.Secure.getString(resolver, key)

    private fun putSecure(key: String, value: String?) = Settings.Secure.putString(resolver, key, value)

    private fun isCacheValid(): Boolean {
        val last = Settings.Secure.getLong(resolver, AppKeys.PRESET_TIMESTAMP, 0L)
        return (System.currentTimeMillis() - last) in 0 until CACHE_TTL_MS
    }

    suspend fun readConfig(): Pair<Boolean, List<AppConfig>> = withContext(Dispatchers.IO) {
        val raw = secure(AppKeys.CONFIG) ?: return@withContext false to emptyList<AppConfig>()
        runCatching {
            val json = JSONObject(raw)
            json.optBoolean("enabled", false) to json.optJSONObject("apps")?.toAppConfigs().orEmpty()
        }.onFailure { Log.e(TAG, "readConfig", it) }
            .getOrDefault(false to emptyList<AppConfig>())
    }

    suspend fun writeConfig(enabled: Boolean, apps: List<AppConfig>) = withContext(Dispatchers.IO) {
        runCatching {
            val appsJson = JSONObject()
            apps.forEach { appsJson.put(it.packageName, JSONObject(it.props)) }
            putSecure(AppKeys.CONFIG, JSONObject().put("enabled", enabled).put("apps", appsJson).toString(2))
        }.onFailure { Log.e(TAG, "writeConfig", it) }
        Unit
    }

    suspend fun readProfiles(): List<DeviceProfile> = withContext(Dispatchers.IO) {
        val raw = secure(AppKeys.USER_PRESETS) ?: return@withContext emptyList<DeviceProfile>()
        runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> arr.getJSONObject(i).toProfile(custom = true) }
        }.onFailure { Log.e(TAG, "readProfiles", it) }
            .getOrDefault(emptyList())
    }

    suspend fun writeProfiles(profiles: List<DeviceProfile>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        profiles.filter { it.isCustom }.forEach {
            arr.put(JSONObject().put("name", it.name).put("props", JSONObject(it.props)))
        }
        putSecure(AppKeys.USER_PRESETS, arr.toString())
    }

    suspend fun fetchRemoteData(forceRefresh: Boolean = false): Pair<List<AppConfig>, List<DeviceProfile>> =
        withContext(Dispatchers.IO) {
            val cached = secure(AppKeys.PRESET_CACHE).orEmpty()
            if (!forceRefresh && cached.isNotBlank() && isCacheValid()) {
                return@withContext parseSpoofJson(cached, defaultCustom = false)
            }
            runCatching {
                val connection = (URL(REMOTE_SYNC_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = HTTP_TIMEOUT_MS
                    readTimeout = HTTP_TIMEOUT_MS
                }
                val text = try {
                    connection.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    connection.disconnect()
                }
                check(text.isNotBlank()) { "Empty response" }
                putSecure(AppKeys.PRESET_CACHE, text)
                Settings.Secure.putLong(resolver, AppKeys.PRESET_TIMESTAMP, System.currentTimeMillis())
                parseSpoofJson(text, defaultCustom = false)
            }.getOrElse { parseSpoofJson(cached, defaultCustom = false) }
        }
}

class AppSpoofing : SettingsPreferenceFragment() {

    private val controller by lazy { AppSpoofController(requireContext()) }

    override fun getMetricsCategory(): Int = MetricsProto.MetricsEvent.HERTZIFY

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent { SettingsTheme { AppSpoofingMainScreen(controller, requireContext().packageManager) } }
    }
}

@Stable
private class PropsForm(props: Map<String, String> = emptyMap()) {
    var manufacturer by mutableStateOf("")
    var model by mutableStateOf("")
    val extras = mutableStateListOf<Pair<String, String>>()

    val isValid: Boolean get() = manufacturer.isNotBlank() && model.isNotBlank()

    init { load(props) }

    fun load(props: Map<String, String>) {
        manufacturer = props[AppSpoofConstants.FIELD_MANUFACTURER].orEmpty()
        model = props[AppSpoofConstants.FIELD_MODEL].orEmpty()
        extras.clear()
        props.forEach { (k, v) -> if (k !in AppSpoofConstants.CORE_KEYS) extras.add(k to v) }
    }

    fun toProps(): Map<String, String> = buildMap {
        put(AppSpoofConstants.FIELD_MANUFACTURER, manufacturer.trim())
        put(AppSpoofConstants.FIELD_MODEL, model.trim())
        extras.forEach { (k, v) -> if (k.isNotBlank()) put(k.trim(), v) }
    }
}

@Composable
fun AppSpoofingMainScreen(controller: AppSpoofController, pm: PackageManager) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var isMasterEnabled by remember { mutableStateOf(false) }
    var configs by remember { mutableStateOf<List<AppConfig>>(emptyList()) }
    var profiles by remember { mutableStateOf<List<DeviceProfile>>(emptyList()) }
    var installedApps by remember { mutableStateOf<List<AppPickerEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var isAutoSyncing by remember { mutableStateOf(false) }
    var expandedPackage by remember { mutableStateOf<String?>(null) }
    var showProfileManager by remember { mutableStateOf(false) }
    var pinned by remember { mutableStateOf<Set<String>>(emptySet()) }

    val installedPkgs = remember(installedApps) { installedApps.mapTo(HashSet()) { it.packageName } }
    val configMap = remember(configs) { configs.associateBy { it.packageName } }

    fun applyApps(newApps: List<AppConfig>) {
        configs = newApps
        if (query.isEmpty()) pinned = newApps.mapTo(HashSet()) { it.packageName }
    }

    fun persist(newConfigs: List<AppConfig>) {
        configs = newConfigs
        scope.launch { controller.writeConfig(isMasterEnabled, newConfigs) }
    }

    fun setConfig(pkg: String, props: Map<String, String>?) {
        persist(configs.filterNot { it.packageName == pkg } + listOfNotNull(props?.let { AppConfig(pkg, it) }))
    }

    fun syncRemote() {
        if (isAutoSyncing) return
        scope.launch {
            isAutoSyncing = true
            try {
                val (remoteApps, remoteProfiles) = controller.fetchRemoteData(forceRefresh = true)
                if (remoteProfiles.isNotEmpty()) {
                    profiles = mergeProfiles(profiles.filter { it.isCustom }, remoteProfiles)
                }
                val valid = remoteApps.filter { it.packageName in installedPkgs }
                if (valid.isNotEmpty()) {
                    controller.writeConfig(isMasterEnabled, valid)
                    applyApps(valid)
                }
                context.toast(R.string.spoof_ap_auto_sync_success)
            } finally {
                isAutoSyncing = false
            }
        }
    }

    LaunchedEffect(Unit) {
        val apps = withContext(Dispatchers.IO) { loadInstalledApps(pm) }
        installedApps = apps
        val valid = apps.mapTo(HashSet()) { it.packageName }

        val (enabled, saved) = controller.readConfig()
        val cleaned = saved.filter { it.packageName in valid }
        if (cleaned.size != saved.size) controller.writeConfig(enabled, cleaned)

        isMasterEnabled = enabled
        configs = cleaned
        pinned = cleaned.mapTo(HashSet()) { it.packageName }

        val (_, remote) = controller.fetchRemoteData()
        profiles = mergeProfiles(controller.readProfiles(), remote)
        isLoading = false
    }

    LaunchedEffect(query) {
        if (query.isEmpty()) pinned = configs.mapTo(HashSet()) { it.packageName }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val (apps, imported) = withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().decodeToString() }.orEmpty()
                    parseSpoofJson(text, defaultCustom = true)
                }
                check(apps.isNotEmpty() || imported.isNotEmpty()) {
                    context.getString(R.string.spoof_ap_import_empty)
                }
                if (apps.isNotEmpty()) {
                    val valid = apps.filter { it.packageName in installedPkgs }
                    controller.writeConfig(isMasterEnabled, valid)
                    applyApps(valid)
                }
                if (imported.isNotEmpty()) {
                    val merged = (profiles + imported).distinctBy { it.name }
                    profiles = merged
                    controller.writeProfiles(merged)
                }
            }.onSuccess {
                context.toast(R.string.spoof_ap_import_success)
            }.onFailure {
                Toast.makeText(
                    context,
                    context.getString(R.string.spoof_ap_import_failed, it.message.orEmpty()),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val filteredApps = remember(query, showSystem, installedApps, pinned) {
        installedApps.asSequence()
            .filter { showSystem || !it.isSystem || it.packageName in pinned }
            .filter { query.isEmpty() || it.label.contains(query, true) || it.packageName.contains(query, true) }
            .sortedWith(
                compareByDescending<AppPickerEntry> { it.packageName in pinned }
                    .thenBy { it.label.lowercase() }
            )
            .toList()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            HeaderCard(
                title = stringResource(R.string.spoof_ap_title),
                summary = when {
                    !isMasterEnabled -> stringResource(R.string.spoof_ap_disabled)
                    configs.isNotEmpty() -> stringResource(R.string.spoof_ap_configured_apps, configs.size)
                    else -> stringResource(R.string.spoof_ap_no_apps)
                },
                checked = isMasterEnabled,
                onCheckedChange = { checked ->
                    isMasterEnabled = checked
                    scope.launch { controller.writeConfig(checked, configs) }
                }
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier.weight(1f),
                    shape = ButtonShape
                ) {
                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.spoof_ap_import), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { showProfileManager = true },
                    modifier = Modifier.weight(1f),
                    shape = ButtonShape
                ) {
                    Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.spoof_ap_manage_profiles), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showSystem,
                    onClick = { showSystem = !showSystem },
                    label = { Text(stringResource(R.string.spoof_ap_system_apps)) },
                    leadingIcon = if (showSystem) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    }
                )
                FilledTonalButton(
                    onClick = { syncRemote() },
                    enabled = !isAutoSyncing,
                    shape = ButtonShape
                ) {
                    Text(
                        text = stringResource(
                            if (isAutoSyncing) R.string.spoof_ap_syncing else R.string.spoof_ap_auto_sync
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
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
                    onSave = { setConfig(app.packageName, it) }
                )
            }
        }
    }

    if (showProfileManager) {
        ProfileManagerSheet(
            profiles = profiles,
            onDismiss = { showProfileManager = false },
            onSaveProfiles = { newProfiles ->
                profiles = newProfiles
                scope.launch { controller.writeProfiles(newProfiles) }
            }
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
    val pm = context.packageManager
    val enabled = config != null

    val form = remember(config) { PropsForm(config?.props.orEmpty()) }
    var attempted by remember(app.packageName) { mutableStateOf(false) }
    var showProfilePicker by remember { mutableStateOf(false) }

    val configSummary = config?.let {
        DeviceProfile(app.packageName, it.props).summary
    }.orEmpty()

    val icon by produceState<Drawable?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) { runCatching { app.info.loadIcon(pm) }.getOrNull() }
    }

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
                AndroidView(
                    factory = { ImageView(it) },
                    update = { it.setImageDrawable(icon) },
                    modifier = Modifier.size(40.dp)
                )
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
                            configSummary.ifEmpty { stringResource(R.string.spoof_ap_configured) }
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
                        when {
                            !checked -> {
                                onSave(null)
                                onExpandedChange(false)
                            }
                            form.isValid -> {
                                onSave(form.toProps())
                                onExpandedChange(true)
                            }
                            else -> onExpandedChange(true)
                        }
                    }
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    PropsEditor(form, showError = attempted)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showProfilePicker = true },
                            shape = ButtonShape
                        ) {
                            Text(stringResource(R.string.spoof_ap_use_profile))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { onExpandedChange(false) }) {
                                Text(stringResource(android.R.string.cancel))
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (form.isValid) {
                                        onSave(form.toProps())
                                        onExpandedChange(false)
                                    } else {
                                        attempted = true
                                        context.toast(R.string.spoof_ap_required)
                                    }
                                },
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

    if (showProfilePicker) {
        Sheet(onDismiss = { showProfilePicker = false }) {
            SheetTitle(stringResource(R.string.spoof_ap_select_profile))
            ProfileList(profiles, onClick = {
                form.load(it.props)
                showProfilePicker = false
            })
        }
    }
}

@Composable
private fun ProfileManagerSheet(
    profiles: List<DeviceProfile>,
    onDismiss: () -> Unit,
    onSaveProfiles: (List<DeviceProfile>) -> Unit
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
        when {
            name.isEmpty() -> {
                attempted = true
                context.toast(R.string.spoof_ap_error_empty_name)
                return
            }
            !form.isValid -> {
                attempted = true
                context.toast(R.string.spoof_ap_required)
                return
            }
        }
        val saved = DeviceProfile(name, form.toProps(), true)
        val replaced = profiles.any { it.name == editOriginal }
        val updated = profiles
            .filterNot { it.name == name && it.name != editOriginal }
            .map { if (it.name == editOriginal) saved else it }
            .let { if (replaced) it else it + saved }
        onSaveProfiles(updated)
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
                    if (profile.isCustom) openEditor(profile)
                    else context.toast(R.string.spoof_ap_cannot_edit_builtin)
                }
            ) { profile ->
                if (profile.isCustom) {
                    IconButton(onClick = { onSaveProfiles(profiles.filterNot { it.name == profile.name }) }) {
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
                PropsEditor(form, showError = attempted, hints = true)
            }

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { editorOpen = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = ::saveEditor, shape = ButtonShape) {
                    Text(stringResource(R.string.spoof_ap_save))
                }
            }
        }
    }
}

@Composable
private fun HeaderCard(title: String, summary: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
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
                    text = title,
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
private fun PropsEditor(form: PropsForm, showError: Boolean, hints: Boolean = false) {
    Column(Modifier.fillMaxWidth()) {
        PropField(
            value = form.manufacturer,
            onValueChange = { form.manufacturer = it },
            label = stringResource(R.string.spoof_ap_key_manufacturer),
            hint = if (hints) stringResource(R.string.spoof_ap_hint_manufacturer) else null,
            isError = showError && form.manufacturer.isBlank(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        PropField(
            value = form.model,
            onValueChange = { form.model = it },
            label = stringResource(R.string.spoof_ap_key_model),
            hint = if (hints) stringResource(R.string.spoof_ap_hint_model) else null,
            isError = showError && form.model.isBlank(),
            modifier = Modifier.fillMaxWidth()
        )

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
        placeholder = { hint?.let { Text(it) } },
        singleLine = true,
        isError = isError,
        shape = ItemShape
    )
}
