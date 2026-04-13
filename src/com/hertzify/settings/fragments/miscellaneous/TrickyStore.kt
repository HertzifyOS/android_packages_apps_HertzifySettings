@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hertzify.settings.fragments.miscellaneous

import android.app.ActivityManager
import android.content.Context
import android.content.om.OverlayManager
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.android.internal.logging.nano.MetricsProto
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settingslib.spa.framework.theme.SettingsTheme
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DEFAULT_KEYBOX_NAME = "keybox.xml"
private const val MAX_KEYBOX_BYTES = 64 * 1024
private const val MAX_TARGET_BYTES = 256 * 1024
private const val MAX_ERROR_LINE_CHARS = 60
private const val ICON_PX = 96

private val TARGET_LINE_REGEX = Regex(
    """^(android|[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+)[?!]?$"""
)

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
    ".systemui.plugin", ".theme", ".iconpack"
)

private val CardShape = RoundedCornerShape(24.dp)
private val ItemShape = RoundedCornerShape(20.dp)
private val ButtonShape = RoundedCornerShape(16.dp)
private val IconShape = RoundedCornerShape(10.dp)

private data class TargetApp(
    val info: ApplicationInfo,
    val label: String,
    val isSystem: Boolean
) {
    val pkg: String get() = info.packageName
}

private data class TrickyState(
    val keyboxName: String? = null,
    val targets: Map<String, TrickyStore.TargetMode> = emptyMap()
)

private data class TargetManagerData(
    val apps: List<TargetApp>,
    val targets: Map<String, TrickyStore.TargetMode>
)

class TrickyStore : SettingsPreferenceFragment() {

    override fun getMetricsCategory(): Int = MetricsProto.MetricsEvent.HERTZIFY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.spoof_ts_title)
    }
    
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
                val mode = entries.firstOrNull {
                    it.symbol.isNotEmpty() && line.endsWith(it.symbol)
                } ?: AUTO
                return line.removeSuffix(mode.symbol) to mode
            }
        }
    }

    companion object {
        const val TS_KEYBOX_KEY = "spoof_trickystore_keybox"
        const val TS_KEYBOX_NAME_KEY = "spoof_trickystore_keybox_name"
        const val TS_TARGET_KEY = "spoof_trickystore_target"

        fun killPackages(context: Context) {
            val am = context.getSystemService(ActivityManager::class.java)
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
    }
}

private fun Context.secure(key: String): String? =
    Settings.Secure.getString(contentResolver, key)

private fun Context.putSecure(key: String, value: String?) {
    check(Settings.Secure.putString(contentResolver, key, value)) {
        getString(R.string.spoof_ts_write_failed)
    }
}

private fun Context.parseImportedTargets(text: String): Map<String, TrickyStore.TargetMode> {
    val result = LinkedHashMap<String, TrickyStore.TargetMode>()
    text.removePrefix("\uFEFF").lineSequence().forEachIndexed { index, raw ->
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
        require(TARGET_LINE_REGEX.matches(line)) {
            getString(
                R.string.spoof_ts_target_line_invalid,
                index + 1,
                line.take(MAX_ERROR_LINE_CHARS)
            )
        }
        val (pkg, mode) = TrickyStore.TargetMode.fromLine(line)
        result[pkg] = mode
    }
    require(result.isNotEmpty()) { getString(R.string.spoof_ts_target_list_no_entries) }
    return result
}

private fun Context.readUriBytes(uri: Uri, maxBytes: Int): ByteArray {
    val input = contentResolver.openInputStream(uri)
        ?: error(getString(R.string.spoof_ts_file_unreadable))
    return input.use { stream ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            require(out.size() + n <= maxBytes) { getString(R.string.spoof_ts_file_too_large) }
            out.write(buf, 0, n)
        }
        out.toByteArray()
    }
}

private fun Context.fileName(uri: Uri): String {
    val name = runCatching {
        contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
    return name ?: uri.lastPathSegment ?: DEFAULT_KEYBOX_NAME
}

private fun Context.importKeybox(uri: Uri) {
    val bytes = readUriBytes(uri, MAX_KEYBOX_BYTES)
    require(bytes.isNotEmpty()) { getString(R.string.spoof_ts_file_empty) }
    putSecure(TrickyStore.TS_KEYBOX_KEY, Base64.encodeToString(bytes, Base64.NO_WRAP))
    putSecure(TrickyStore.TS_KEYBOX_NAME_KEY, fileName(uri))
    TrickyStore.killPackages(this)
}

private fun Context.deleteKeybox() {
    putSecure(TrickyStore.TS_KEYBOX_KEY, null)
    putSecure(TrickyStore.TS_KEYBOX_NAME_KEY, null)
    TrickyStore.killPackages(this)
}

private fun Context.importTargets(uri: Uri) {
    val text = readUriBytes(uri, MAX_TARGET_BYTES).decodeToString()
    TrickyStore.saveTargets(this, parseImportedTargets(text))
}

private fun Context.loadState(): TrickyState {
    val installed = packageManager.getInstalledPackages(0)
        .mapTo(HashSet()) { it.packageName }
    val saved = TrickyStore.readTargets(this)
    val cleaned = saved.filterKeys { it in installed }
    if (cleaned.size != saved.size) TrickyStore.saveTargets(this, cleaned)

    val hasKeybox = !secure(TrickyStore.TS_KEYBOX_KEY).isNullOrEmpty()
    return TrickyState(
        keyboxName = if (hasKeybox) {
            secure(TrickyStore.TS_KEYBOX_NAME_KEY) ?: DEFAULT_KEYBOX_NAME
        } else {
            null
        },
        targets = cleaned
    )
}

private fun Context.overlayPackages(): Set<String> = runCatching {
    val om = getSystemService(OverlayManager::class.java)
    val user = Process.myUserHandle()
    OVERLAY_TARGETS
        .flatMap { om.getOverlayInfosForTarget(it, user) }
        .mapTo(HashSet()) { it.packageName }
}.getOrDefault(emptySet())

private fun Context.loadTargetManagerData(): TargetManagerData {
    val pm = packageManager
    val overlays = overlayPackages()
    val apps = pm.getInstalledApplications(0)
        .filter { app ->
            app.packageName !in overlays &&
                EXCLUDED_SUFFIXES.none { app.packageName.endsWith(it) }
        }
        .map { app ->
            TargetApp(
                info = app,
                label = app.loadLabel(pm).toString(),
                isSystem = app.flags and ApplicationInfo.FLAG_SYSTEM != 0
            )
        }
    return TargetManagerData(apps, TrickyStore.readTargets(this))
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

    fun toast(msg: String, duration: Int = Toast.LENGTH_SHORT) {
        Toast.makeText(context, msg, duration).show()
    }

    fun launchSafely(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(
                    context.getString(R.string.spoof_ts_failed, e.message.orEmpty()),
                    Toast.LENGTH_LONG
                )
            }
        }
    }

    suspend fun refresh() {
        state = withContext(Dispatchers.IO) { context.loadState() }
    }

    fun runTask(@StringRes successRes: Int? = null, block: () -> Unit) {
        launchSafely {
            withContext(Dispatchers.IO) { block() }
            successRes?.let { toast(context.getString(it)) }
            refresh()
        }
    }

    fun openTargetManager() {
        if (loadingApps) return
        loadingApps = true
        launchSafely {
            try {
                managerData = withContext(Dispatchers.IO) { context.loadTargetManagerData() }
            } finally {
                loadingApps = false
            }
        }
    }

    LaunchedEffect(Unit) { launchSafely { refresh() } }

    val keyboxPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runTask(R.string.spoof_ts_keybox_imported) { context.importKeybox(uri) }
        }
    }

    val targetPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runTask(R.string.spoof_ts_target_list_imported) { context.importTargets(uri) }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
    ) {
        item { HeaderCard(state) }

        item { SectionTitle(stringResource(R.string.spoof_ts_keybox_management)) }

        item {
            SectionCard {
                ActionButton(
                    text = stringResource(R.string.spoof_ts_import_keybox),
                    icon = Icons.Default.Upload,
                    onClick = { keyboxPicker.launch(arrayOf("*/*")) }
                )
                ActionButton(
                    text = stringResource(R.string.spoof_ts_delete_keybox),
                    icon = Icons.Default.Delete,
                    onClick = { confirmKeybox = true },
                    enabled = state.keyboxName != null,
                    danger = true
                )
            }
        }

        item { SectionTitle(stringResource(R.string.spoof_ts_target_configuration)) }

        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TrickyStore.TargetMode.entries.forEach { mode ->
                        StatTile(
                            value = state.targets.values.count { it == mode },
                            label = stringResource(mode.labelRes),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Button(
                    onClick = { openTargetManager() },
                    enabled = !loadingApps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = ButtonShape
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.List,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (loadingApps) R.string.spoof_ts_loading_apps
                            else R.string.spoof_ts_manage_target_apps
                        ),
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
                    enabled = state.targets.isNotEmpty(),
                    danger = true
                )
            }
        }
    }

    if (confirmKeybox) {
        ConfirmDialog(
            title = stringResource(R.string.spoof_ts_delete_keybox_title),
            message = stringResource(R.string.spoof_ts_delete_keybox_message),
            onDismiss = { confirmKeybox = false },
            onConfirm = {
                confirmKeybox = false
                runTask(R.string.spoof_ts_keybox_deleted) { context.deleteKeybox() }
            }
        )
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.spoof_ts_clear_targets_title),
            message = stringResource(R.string.spoof_ts_clear_targets_msg),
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
            data = data,
            onTargetsChanged = { targets ->
                runTask { TrickyStore.saveTargets(context, targets) }
            },
            onDismiss = { managerData = null }
        )
    }
}

@Composable
private fun HeaderCard(state: TrickyState) {
    val keyboxStatus = state.keyboxName
        ?.let { stringResource(R.string.spoof_ts_keybox_active, it) }
        ?: stringResource(R.string.spoof_ts_no_keybox)
    val targetStatus = if (state.targets.isEmpty()) {
        stringResource(R.string.spoof_ts_no_targets)
    } else {
        val counts = state.targets.values.groupingBy { it }.eachCount()
        stringResource(
            R.string.spoof_ts_target_summary_format,
            state.targets.size,
            counts[TrickyStore.TargetMode.AUTO] ?: 0,
            counts[TrickyStore.TargetMode.LEAF_HACK] ?: 0,
            counts[TrickyStore.TargetMode.CERT_GEN] ?: 0
        )
    }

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
                    text = stringResource(R.string.spoof_ts_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                listOf(keyboxStatus, targetStatus).forEach { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
private fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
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
    danger: Boolean = false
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
        )
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.spoof_ts_delete),
                    color = MaterialTheme.colorScheme.error
                )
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
    data: TargetManagerData,
    onTargetsChanged: (Map<String, TrickyStore.TargetMode>) -> Unit,
    onDismiss: () -> Unit
) {
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.85f

    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var expandedPkg by remember { mutableStateOf<String?>(null) }
    val targets = remember {
        mutableStateMapOf<String, TrickyStore.TargetMode>().apply { putAll(data.targets) }
    }

    val pinned = remember { data.targets.keys.toSet() }
    val sortedApps = remember(data.apps) {
        data.apps.sortedWith(
            compareByDescending<TargetApp> { it.pkg in pinned }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
        )
    }
    val visibleApps by remember(sortedApps) {
        derivedStateOf {
            val needle = query.trim()
            sortedApps.filter { app ->
                (showSystem || !app.isSystem || app.pkg in pinned || app.pkg in targets) &&
                    (app.label.contains(needle, ignoreCase = true) ||
                        app.pkg.contains(needle, ignoreCase = true))
            }
        }
    }

    fun setMode(pkg: String, mode: TrickyStore.TargetMode?) {
        if (mode == null) targets.remove(pkg) else targets[pkg] = mode
        onTargetsChanged(targets.toMap())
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, bottom = 12.dp),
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
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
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
                    {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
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
                            expandedPkg = app.pkg.takeIf { it != expandedPkg }
                        },
                        onCheckedChange = { checked ->
                            if (checked) {
                                expandedPkg = app.pkg
                            } else if (expandedPkg == app.pkg) {
                                expandedPkg = null
                            }
                            setMode(app.pkg, TrickyStore.TargetMode.AUTO.takeIf { checked })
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
    val icon by produceState<ImageBitmap?>(null, app.pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                app.info.loadIcon(pm)
                    .toBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
                    .asImageBitmap()
            }.getOrNull()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = ItemShape,
        color = if (mode != null) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val iconModifier = Modifier
                    .size(40.dp)
                    .clip(IconShape)
                icon?.let {
                    Image(bitmap = it, contentDescription = null, modifier = iconModifier)
                } ?: Box(iconModifier.background(MaterialTheme.colorScheme.surfaceVariant))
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

            AnimatedVisibility(visible = expanded && mode != null) {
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
