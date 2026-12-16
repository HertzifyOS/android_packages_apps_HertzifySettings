@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hertzify.settings.fragments.miscellaneous

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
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
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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

private const val TAG = "AppSpoofing"
private const val MAX_IMPORT_BYTES = 512 * 1024

private val ItemShape = RoundedCornerShape(20.dp)
private val ButtonShape = RoundedCornerShape(16.dp)

private object AppKeys {
    const val CONFIG = "spoof_appprops_config"
    const val USER_PRESETS = "app_spoofing_user_presets"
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

private fun parseSpoofJson(text: String): Pair<List<AppConfig>, List<DeviceProfile>> {
    val json = JSONObject(text)
    val apps = json.optJSONObject("apps")?.toAppConfigs().orEmpty()
    val profiles = json.optJSONArray("profiles")?.let { arr ->
        List(arr.length()) { i -> arr.getJSONObject(i).toProfile(custom = true) }
    }.orEmpty()
    return apps to profiles
}

private fun mergeProfiles(custom: List<DeviceProfile>): List<DeviceProfile> =
    (AppSpoofConstants.DEFAULT_PROFILES + custom).distinctBy { it.name }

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

    private fun putSecure(key: String, value: String?) {
        Settings.Secure.putString(resolver, key, value)
    }

    fun installedPackages(): Set<String> =
        context.packageManager.getInstalledPackages(0).mapTo(HashSet()) { it.packageName }

    suspend fun readConfig(): Pair<Boolean, List<AppConfig>> = withContext(Dispatchers.IO) {
        val raw = Settings.Secure.getString(resolver, AppKeys.CONFIG)
            ?: return@withContext false to emptyList<AppConfig>()
        runCatching {
            val json = JSONObject(raw)
            json.optBoolean("enabled", false) to json.optJSONObject("apps")?.toAppConfigs().orEmpty()
        }.onFailure { Log.e(TAG, "readConfig", it) }
            .getOrDefault(false to emptyList<AppConfig>())
    }

    suspend fun writeConfig(enabled: Boolean, apps: List<AppConfig>) = withContext(Dispatchers.IO) {
        val appsJson = JSONObject()
        apps.forEach { appsJson.put(it.packageName, JSONObject(it.props)) }
        putSecure(AppKeys.CONFIG, JSONObject().put("enabled", enabled).put("apps", appsJson).toString(2))
    }

    suspend fun readCustomProfiles(): List<DeviceProfile> = withContext(Dispatchers.IO) {
        val raw = Settings.Secure.getString(resolver, AppKeys.USER_PRESETS)
            ?: return@withContext emptyList<DeviceProfile>()
        runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> arr.getJSONObject(i).toProfile(custom = true) }
        }.onFailure { Log.e(TAG, "readCustomProfiles", it) }
            .getOrDefault(emptyList())
    }

    suspend fun writeCustomProfiles(profiles: List<DeviceProfile>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        profiles.filter { it.isCustom }.forEach {
            arr.put(JSONObject().put("name", it.name).put("props", JSONObject(it.props)))
        }
        putSecure(AppKeys.USER_PRESETS, arr.toString())
    }

    suspend fun exportTo(uri: Uri): Unit = withContext(Dispatchers.IO) {
        val (enabled, apps) = readConfig()
        val profiles = readCustomProfiles()
        val json = JSONObject()
            .put("enabled", enabled)
            .put("apps", JSONObject().apply {
                apps.forEach { put(it.packageName, JSONObject(it.props)) }
            })
            .put("profiles", JSONArray().apply {
                profiles.forEach { put(JSONObject().put("name", it.name).put("props", JSONObject(it.props))) }
            })
            .toString(2)
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: error("Unable to open destination")
        output.use { it.write(json.toByteArray(Charsets.UTF_8)) }
    }

    suspend fun importFrom(uri: Uri): Unit = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
            require(bytes.size <= MAX_IMPORT_BYTES) { "Config file is too large" }
            bytes.decodeToString()
        }.orEmpty()
        require(text.isNotBlank()) { context.getString(R.string.spoof_ap_import_empty) }

        val (apps, profiles) = parseSpoofJson(text)
        require(apps.isNotEmpty() || profiles.isNotEmpty()) {
            context.getString(R.string.spoof_ap_import_empty)
        }

        val installed = installedPackages()
        val currentEnabled = readConfig().first
        val importedEnabled = JSONObject(text).optBoolean("enabled", currentEnabled)
        writeConfig(importedEnabled, apps.filter { it.packageName in installed })

        val importedNames = profiles.mapTo(HashSet()) { it.name }
        writeCustomProfiles(readCustomProfiles().filterNot { it.name in importedNames } + profiles)
    }
}

class AppSpoofing : SettingsPreferenceFragment() {

    private val controller by lazy { AppSpoofController(requireContext()) }
    private val reloadTrigger = mutableStateOf(0)

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) performImport(uri) }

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
        menu.add(0, 1, 0, R.string.spoof_ap_import).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.add(0, 2, 0, R.string.spoof_ap_export).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        1 -> {
            importLauncher.launch(arrayOf("application/json", "*/*"))
            true
        }
        2 -> {
            exportLauncher.launch("app_spoofing.json")
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private fun performImport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val ok = runCatching { controller.importFrom(uri) }
                .onFailure { Log.e(TAG, "import failed", it) }
                .isSuccess
            if (ok) reloadTrigger.value += 1
            if (isAdded) {
                Toast.makeText(
                    context,
                    if (ok) R.string.spoof_ap_import_success else R.string.spoof_ap_import_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun performExport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val ok = runCatching { controller.exportTo(uri) }
                .onFailure { Log.e(TAG, "export failed", it) }
                .isSuccess
            if (isAdded) {
                Toast.makeText(
                    context,
                    if (ok) R.string.spoof_ap_export_success else R.string.spoof_ap_export_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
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

@Stable
private class PropsForm(props: Map<String, String> = emptyMap()) {
    var manufacturer by mutableStateOf("")
    var model by mutableStateOf("")
    val extras = mutableStateListOf<Pair<String, String>>()

    val isValid: Boolean get() = manufacturer.isNotBlank() && model.isNotBlank()

    init { load(props) }

    fun load(props: Map<String, String>) {
        applyCore(props)
        extras.clear()
        props.forEach { (k, v) -> if (k !in AppSpoofConstants.CORE_KEYS) extras.add(k to v) }
    }

    fun applyCore(props: Map<String, String>) {
        manufacturer = props[AppSpoofConstants.FIELD_MANUFACTURER].orEmpty()
        model = props[AppSpoofConstants.FIELD_MODEL].orEmpty()
    }

    fun toProps(): Map<String, String> = buildMap {
        put(AppSpoofConstants.FIELD_MANUFACTURER, manufacturer.trim())
        put(AppSpoofConstants.FIELD_MODEL, model.trim())
        extras.forEach { (k, v) -> if (k.isNotBlank()) put(k.trim(), v) }
    }
}

@Composable
fun AppSpoofingMainScreen(controller: AppSpoofController, pm: PackageManager, reloadKey: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isMasterEnabled by remember { mutableStateOf(false) }
    var configs by remember { mutableStateOf<List<AppConfig>>(emptyList()) }
    var customProfiles by remember { mutableStateOf<List<DeviceProfile>>(emptyList()) }
    var installedApps by remember { mutableStateOf<List<AppPickerEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var query by rememberSaveable { mutableStateOf("") }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    var showConfiguredOnly by rememberSaveable { mutableStateOf(false) }
    var expandedPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var showProfileManager by rememberSaveable { mutableStateOf(false) }

    val profiles = remember(customProfiles) { mergeProfiles(customProfiles) }
    val configMap = remember(configs) { configs.associateBy { it.packageName } }

    fun persist(newConfigs: List<AppConfig>) {
        configs = newConfigs
        scope.launch { controller.writeConfig(isMasterEnabled, newConfigs) }
    }

    fun setConfig(pkg: String, props: Map<String, String>?) {
        persist(configs.filterNot { it.packageName == pkg } + listOfNotNull(props?.let { AppConfig(pkg, it) }))
    }

    LaunchedEffect(reloadKey) {
        isLoading = true
        val apps = withContext(Dispatchers.IO) { loadInstalledApps(pm) }
        installedApps = apps
        val (enabled, saved) = controller.readConfig()
        val valid = apps.mapTo(HashSet()) { it.packageName }
        val cleaned = saved.filter { it.packageName in valid }
        if (cleaned.size != saved.size) controller.writeConfig(enabled, cleaned)
        isMasterEnabled = enabled
        configs = cleaned
        customProfiles = controller.readCustomProfiles()
        isLoading = false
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
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            HeaderCard(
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
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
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
            onSaveCustom = { newCustom ->
                customProfiles = newCustom
                scope.launch { controller.writeCustomProfiles(newCustom) }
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
    val enabled = config != null
    val form = remember(config) { PropsForm(config?.props.orEmpty()) }
    var attempted by rememberSaveable(app.packageName) { mutableStateOf(false) }
    var showAdvanced by rememberSaveable(app.packageName) { mutableStateOf(false) }

    val icon by produceState<Drawable?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) { runCatching { app.info.loadIcon(context.packageManager) }.getOrNull() }
    }
    val summary = config?.let { DeviceProfile(app.packageName, it.props).summary }.orEmpty()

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
                            if (form.isValid) onSave(form.toProps())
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
                                selected = form.manufacturer == profile.props[AppSpoofConstants.FIELD_MANUFACTURER] &&
                                    form.model == profile.props[AppSpoofConstants.FIELD_MODEL],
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
                            onClick = { onExpandedChange(false) },
                            modifier = Modifier.weight(1f),
                            shape = ButtonShape
                        ) {
                            Text(stringResource(android.R.string.cancel))
                        }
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
    onDismiss: () -> Unit,
    onSaveCustom: (List<DeviceProfile>) -> Unit
) {
    val context = LocalContext.current
    val form = remember { PropsForm() }
    val custom = profiles.filter { it.isCustom }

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
        if (!form.isValid) {
            attempted = true
            context.toast(R.string.spoof_ap_required)
            return
        }
        val saved = DeviceProfile(name, form.toProps(), isCustom = true)
        onSaveCustom(custom.filterNot { it.name == name || it.name == editOriginal } + saved)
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
                    IconButton(onClick = { onSaveCustom(custom.filterNot { it.name == profile.name }) }) {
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
