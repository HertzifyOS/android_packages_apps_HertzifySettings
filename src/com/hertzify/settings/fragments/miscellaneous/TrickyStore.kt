@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hertzify.settings.fragments.miscellaneous

import android.app.ActivityManager
import android.content.Context
import android.content.om.OverlayManager
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Base64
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.internal.logging.nano.MetricsProto
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settingslib.spa.framework.theme.SettingsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object TsKeys {
    const val KEYBOX = "spoof_trickystore_keybox"
    const val KEYBOX_NAME = "spoof_trickystore_keybox_name"
    const val TARGET = "spoof_trickystore_target"
}

private const val DEFAULT_KEYBOX_NAME = "keybox.xml"

private val KILL_PACKAGES = listOf(
    "com.google.android.gms.unstable",
    "com.google.android.gms",
    "com.android.vending"
)

private val OVERLAY_TARGETS = listOf(
    "android", "com.android.systemui", "com.android.settings", "com.android.launcher3"
)

private val EXCLUDED_SUFFIXES = listOf(
    ".auto_generated", ".appsearch", ".backup", ".carrier",
    ".cellbroadcast", ".cts", ".federated", ".ims", ".overlay",
    ".qti", ".qualcomm", ".resources", ".systemui.clocks",
    ".systemui.plugin", ".theme", ".iconpack",
)

private val ItemShape = RoundedCornerShape(20.dp)
private val ButtonShape = RoundedCornerShape(16.dp)

data class TargetApp(val info: ApplicationInfo, val label: String, val isSystem: Boolean) {
    val pkg: String get() = info.packageName
}

data class TargetStats(val total: Int = 0, val auto: Int = 0, val leaf: Int = 0, val cert: Int = 0) {
    fun formatSummary(context: Context): String =
        if (total > 0) {
            context.getString(R.string.spoof_ts_target_summary_format, total, auto, leaf, cert)
        } else {
            ""
        }
}

private data class TrickyState(
    val keyboxName: String? = null,
    val stats: TargetStats = TargetStats()
)

private class TargetManagerData(
    val apps: List<TargetApp>,
    val targets: Map<String, TrickyStore.TargetMode>
)

private fun Context.secure(key: String): String? = Settings.Secure.getString(contentResolver, key)

private fun Context.putSecure(key: String, value: String?) {
    Settings.Secure.putString(contentResolver, key, value)
}

private fun Context.installedPackageNames(): Set<String> =
    packageManager.getInstalledPackages(0).mapTo(HashSet()) { it.packageName }

private fun Context.readUriBytes(uri: Uri): ByteArray =
    contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)

class TrickyStore : SettingsPreferenceFragment() {

    override fun getMetricsCategory(): Int = MetricsProto.MetricsEvent.HERTZIFY

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent { SettingsTheme { TrickyStoreScreen() } }
    }

    enum class TargetMode(val symbol: String, @StringRes val labelRes: Int) {
        AUTO("", R.string.spoof_ts_target_mode_auto),
        LEAF_HACK("?", R.string.spoof_ts_target_mode_leaf),
        CERT_GEN("!", R.string.spoof_ts_target_mode_cert);

        companion object {
            fun fromLine(line: String): Pair<String, TargetMode> {
                val mode = entries.firstOrNull { it.symbol.isNotEmpty() && line.endsWith(it.symbol) } ?: AUTO
                return line.removeSuffix(mode.symbol) to mode
            }
        }
    }

    companion object {
        const val TS_KEYBOX_KEY = TsKeys.KEYBOX
        const val TS_KEYBOX_NAME_KEY = TsKeys.KEYBOX_NAME
        const val TS_TARGET_KEY = TsKeys.TARGET

        fun killPackages(context: Context) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            KILL_PACKAGES.forEach { pkg -> runCatching { am.forceStopPackage(pkg) } }
        }

        fun readTargets(context: Context): Map<String, TargetMode> =
            parseTargets(context.secure(TS_TARGET_KEY).orEmpty())

        fun saveTargets(context: Context, targets: Map<String, TargetMode>?) {
            val text = targets
                ?.takeIf { it.isNotEmpty() }
                ?.entries
                ?.joinToString("\n") { "${it.key}${it.value.symbol}" }
            context.putSecure(TS_TARGET_KEY, text)
        }

        fun parseTargets(raw: String): Map<String, TargetMode> =
            raw.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .associate { TargetMode.fromLine(it) }

        fun calculateStats(targets: Map<String, TargetMode>): TargetStats {
            val counts = targets.values.groupingBy { it }.eachCount()
            return TargetStats(
                total = targets.size,
                auto = counts[TargetMode.AUTO] ?: 0,
                leaf = counts[TargetMode.LEAF_HACK] ?: 0,
                cert = counts[TargetMode.CERT_GEN] ?: 0
            )
        }

        private fun overlayPackages(context: Context): Set<String> = runCatching {
            val om = context.getSystemService(Context.OVERLAY_SERVICE) as OverlayManager
            val user = Process.myUserHandle()
            OVERLAY_TARGETS
                .flatMap { om.getOverlayInfosForTarget(it, user) }
                .mapTo(HashSet()) { it.packageName }
        }.getOrDefault(emptySet())

        suspend fun loadTargetManagerData(context: Context): Pair<List<TargetApp>, Map<String, TargetMode>> =
            withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val overlays = overlayPackages(context)
                val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    .asSequence()
                    .filter { app ->
                        val pkg = app.packageName
                        pkg !in overlays && EXCLUDED_SUFFIXES.none { suffix -> pkg.endsWith(suffix) }
                    }
                    .map { app ->
                        TargetApp(
                            info = app,
                            label = app.loadLabel(pm).toString(),
                            isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                        )
                    }
                    .toList()
                apps to readTargets(context)
            }

        fun getFileNameFromUri(context: Context, uri: Uri): String {
            val name = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val column = cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)
                    if (cursor.moveToFirst()) cursor.getString(column) else null
                }
            }.getOrNull()
            return name ?: uri.lastPathSegment ?: DEFAULT_KEYBOX_NAME
        }
    }
}

@Composable
fun TrickyStoreScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf(TrickyState()) }
    var loadingApps by remember { mutableStateOf(false) }
    var managerData by remember { mutableStateOf<TargetManagerData?>(null) }
    var confirmKeybox by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val hasKeybox = state.keyboxName != null
    val targetSummary = state.stats.formatSummary(context).ifEmpty {
        stringResource(R.string.spoof_ts_no_targets)
    }
    val keyboxSummary = state.keyboxName?.let { stringResource(R.string.spoof_ts_keybox_active, it) }
        ?: stringResource(R.string.spoof_ts_no_keybox)

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun refreshState() {
        scope.launch {
            state = withContext(Dispatchers.IO) {
                val installed = context.installedPackageNames()
                val saved = TrickyStore.readTargets(context)
                val cleaned = saved.filterKeys { it in installed }
                if (cleaned.size != saved.size) TrickyStore.saveTargets(context, cleaned)

                val keyboxPresent = !context.secure(TrickyStore.TS_KEYBOX_KEY).isNullOrEmpty()
                TrickyState(
                    keyboxName = if (keyboxPresent) {
                        context.secure(TrickyStore.TS_KEYBOX_NAME_KEY) ?: DEFAULT_KEYBOX_NAME
                    } else {
                        null
                    },
                    stats = TrickyStore.calculateStats(cleaned)
                )
            }
        }
    }

    fun runTask(@StringRes successRes: Int, block: () -> Unit) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { block() } }
                .onSuccess {
                    toast(context.getString(successRes))
                    refreshState()
                }
                .onFailure { toast(context.getString(R.string.spoof_ts_failed, it.message.orEmpty())) }
        }
    }

    fun openTargetManager() {
        if (loadingApps) return
        scope.launch {
            loadingApps = true
            try {
                val (apps, targets) = TrickyStore.loadTargetManagerData(context)
                managerData = TargetManagerData(apps, targets)
            } finally {
                loadingApps = false
            }
        }
    }

    LaunchedEffect(Unit) { refreshState() }

    val keyboxPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runTask(R.string.spoof_ts_keybox_imported) {
            val encoded = Base64.encodeToString(context.readUriBytes(uri), Base64.NO_WRAP)
            context.putSecure(TrickyStore.TS_KEYBOX_KEY, encoded)
            context.putSecure(TrickyStore.TS_KEYBOX_NAME_KEY, TrickyStore.getFileNameFromUri(context, uri))
            TrickyStore.killPackages(context)
        }
    }

    val targetPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runTask(R.string.spoof_ts_target_list_imported) {
            context.putSecure(TrickyStore.TS_TARGET_KEY, context.readUriBytes(uri).decodeToString())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        HeaderCard(
            title = stringResource(R.string.spoof_ts_title),
            keyboxStatus = keyboxSummary,
            targetStatus = targetSummary
        )

        SectionTitle(stringResource(R.string.spoof_ts_keybox_management))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionButton(
                    text = stringResource(R.string.spoof_ts_import_keybox),
                    icon = Icons.Default.Upload,
                    onClick = { keyboxPicker.launch(arrayOf("*/*")) }
                )
                ActionButton(
                    text = stringResource(R.string.spoof_ts_delete_keybox),
                    icon = Icons.Default.Delete,
                    onClick = { confirmKeybox = true },
                    enabled = hasKeybox,
                    danger = true
                )
            }
        }

        SectionTitle(stringResource(R.string.spoof_ts_target_configuration))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatTile(
                        value = state.stats.auto,
                        label = stringResource(TrickyStore.TargetMode.AUTO.labelRes),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        value = state.stats.leaf,
                        label = stringResource(TrickyStore.TargetMode.LEAF_HACK.labelRes),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        value = state.stats.cert,
                        label = stringResource(TrickyStore.TargetMode.CERT_GEN.labelRes),
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = { openTargetManager() },
                    enabled = !loadingApps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = ButtonShape
                ) {
                    Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (loadingApps) {
                            stringResource(R.string.spoof_ts_loading_apps)
                        } else {
                            stringResource(R.string.spoof_ts_manage_target_apps)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                ActionButton(
                    text = stringResource(R.string.spoof_ts_import_target_list),
                    icon = Icons.Default.Upload,
                    onClick = { targetPicker.launch(arrayOf("text/*", "*/*")) }
                )
                ActionButton(
                    text = stringResource(R.string.spoof_ts_clear_targets_title),
                    icon = Icons.Default.Delete,
                    onClick = { confirmClear = true },
                    enabled = state.stats.total > 0,
                    danger = true
                )
            }
        }
    }

    if (confirmKeybox) {
        ConfirmDialog(
            title = stringResource(R.string.spoof_ts_delete_keybox_title),
            message = stringResource(R.string.spoof_ts_delete_keybox_message),
            confirmText = stringResource(R.string.spoof_ts_delete),
            onDismiss = { confirmKeybox = false },
            onConfirm = {
                confirmKeybox = false
                runTask(R.string.spoof_ts_keybox_deleted) {
                    context.putSecure(TrickyStore.TS_KEYBOX_KEY, null)
                    context.putSecure(TrickyStore.TS_KEYBOX_NAME_KEY, null)
                    TrickyStore.killPackages(context)
                }
            }
        )
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.spoof_ts_clear_targets_title),
            message = stringResource(R.string.spoof_ts_clear_targets_msg),
            confirmText = stringResource(R.string.spoof_ts_delete),
            onDismiss = { confirmClear = false },
            onConfirm = {
                confirmClear = false
                runTask(R.string.spoof_ts_targets_cleared) {
                    TrickyStore.saveTargets(context, null)
                }
            }
        )
    }

    managerData?.let { data ->
        TargetManagerSheet(
            apps = data.apps,
            initialTargets = data.targets,
            onChanged = { refreshState() },
            onDismiss = { managerData = null }
        )
    }
}

@Composable
private fun HeaderCard(title: String, keyboxStatus: String, targetStatus: String) {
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
                    imageVector = Icons.Default.Security,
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
                    text = keyboxStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = targetStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
private fun StatTile(value: Int, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(ButtonShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        shape = ButtonShape,
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (danger) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        ),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

@Composable
private fun TargetManagerSheet(
    apps: List<TargetApp>,
    initialTargets: Map<String, TrickyStore.TargetMode>,
    onChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.85f

    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var expandedPkg by remember { mutableStateOf<String?>(null) }
    val targets = remember {
        mutableStateMapOf<String, TrickyStore.TargetMode>().apply { putAll(initialTargets) }
    }
    var pinned by remember { mutableStateOf(initialTargets.keys.toSet()) }

    LaunchedEffect(query) {
        if (query.isEmpty()) pinned = targets.keys.toSet()
    }

    fun persist() {
        val snapshot = targets.toMap()
        scope.launch {
            withContext(Dispatchers.IO) { TrickyStore.saveTargets(context, snapshot) }
            onChanged()
        }
    }

    fun setMode(pkg: String, mode: TrickyStore.TargetMode?) {
        if (mode == null) targets.remove(pkg) else targets[pkg] = mode
        persist()
    }

    val visibleApps = remember(query, showSystem, pinned, apps) {
        apps.asSequence()
            .filter { showSystem || !it.isSystem || it.pkg in pinned }
            .filter { query.isEmpty() || it.label.contains(query, true) || it.pkg.contains(query, true) }
            .sortedWith(compareByDescending<TargetApp> { it.pkg in pinned }.thenBy { it.label.lowercase() })
            .toList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.spoof_ts_manage_target_apps),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.spoof_ts_close)
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.spoof_ts_search_apps)) },
                leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.spoof_ts_clear)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = ItemShape
            )

            FilterChip(
                selected = showSystem,
                onClick = { showSystem = !showSystem },
                label = { Text(stringResource(R.string.spoof_ts_system_apps)) },
                leadingIcon = if (showSystem) {
                    { Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
                modifier = Modifier.padding(vertical = 8.dp)
            )

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visibleApps, key = { it.pkg }) { app ->
                    TargetAppItem(
                        app = app,
                        mode = targets[app.pkg],
                        expanded = expandedPkg == app.pkg,
                        onToggleExpand = {
                            expandedPkg = if (expandedPkg == app.pkg) null else app.pkg
                        },
                        onCheckedChange = { checked ->
                            if (checked) {
                                expandedPkg = app.pkg
                                setMode(app.pkg, TrickyStore.TargetMode.AUTO)
                            } else {
                                if (expandedPkg == app.pkg) expandedPkg = null
                                setMode(app.pkg, null)
                            }
                        },
                        onModeSelected = { setMode(app.pkg, it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TargetAppItem(
    app: TargetApp,
    mode: TrickyStore.TargetMode?,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
    onModeSelected: (TrickyStore.TargetMode) -> Unit
) {
    val pm = LocalContext.current.packageManager
    val icon by produceState<Drawable?>(null, app.pkg) {
        value = withContext(Dispatchers.IO) { runCatching { app.info.loadIcon(pm) }.getOrNull() }
    }

    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = ItemShape,
        color = if (mode != null) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    ) {
        Column(Modifier.clip(ItemShape)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                        text = app.pkg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (mode != null && !expanded) {
                    Text(
                        text = stringResource(mode.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
                Checkbox(checked = mode != null, onCheckedChange = onCheckedChange)
            }

            AnimatedVisibility(visible = expanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrickyStore.TargetMode.entries.forEach { option ->
                        FilterChip(
                            selected = mode == option,
                            onClick = { onModeSelected(option) },
                            label = { Text(stringResource(option.labelRes)) }
                        )
                    }
                }
            }
        }
    }
}
