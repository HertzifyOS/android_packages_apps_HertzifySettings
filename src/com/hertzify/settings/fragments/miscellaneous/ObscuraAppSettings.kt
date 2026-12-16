/*
 * SPDX-FileCopyrightText: 2026 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hertzify.settings.fragments.miscellaneous

import android.app.ActivityManager
import android.app.ObscuraManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import org.json.JSONObject

data class ObscuraAppEntry(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isSystem: Boolean = false,
    var isHidden: Boolean = false,
    var isLauncherHidden: Boolean = false,
    var isIsolated: Boolean = false,
    var isPlayStoreDetached: Boolean = false,
    var scopeMode: Int = ObscuraManager.SCOPE_MODE_DISABLED,
    var scopeList: Set<String> = emptySet(),
    var restrictInternet: Boolean = false,
    var restrictStorage: Boolean = false,
    var forceDataIsolation: Boolean = false,
    var spoofAdb: Boolean = false,
    var spoofDevOptions: Boolean = false,
    var spoofWirelessDebug: Boolean = false,
    var spoofPkgVerifier: Boolean = false,
    var spoofUsbVerify: Boolean = false,
    var spoofAccessibility: Boolean = false,
    val extraSpoofSettings: Set<String> = emptySet(),
    val extraRestrictedGids: Set<Int> = emptySet(),
)

private val EXCLUDED_SUFFIXES = listOf(
    ".auto_generated", ".appsearch", ".backup", ".carrier",
    ".cellbroadcast", ".cts", ".federated", ".ims", ".overlay",
    ".qti", ".qualcomm", ".resources", ".systemui.clocks",
    ".systemui.plugin", ".theme", ".iconpack",
)

enum class PresetCategory(
    @StringRes val labelRes: Int,
    @StringRes val shortRes: Int,
) {
    ALL(R.string.obscura_cat_all, R.string.obscura_cat_all),
    ROOT(R.string.obscura_cat_root, R.string.obscura_cat_short_root),
    PRIVACY_MODS(R.string.obscura_cat_privacy, R.string.obscura_cat_short_privacy),
    DETECTORS(R.string.obscura_cat_detectors, R.string.obscura_cat_short_detectors),
    TOOLS(R.string.obscura_cat_tools, R.string.obscura_cat_short_tools),
    SHIZUKU(R.string.obscura_cat_shizuku, R.string.obscura_cat_short_shizuku),
}

private val ROOT_MANAGERS_PACKAGES = setOf(
    "com.topjohnwu.magisk",
    "io.github.vvb2060.magisk",
    "io.github.huskydg.magisk",
    "me.weishu.kernelsu",
    "com.rifsxd.ksu",
    "com.sukisu.ultra",
    "io.github.a13e300.ksuwebui",
    "bmax.apatch",
    "me.bmax.apatch",
    "org.apatch",
    "com.dergoogler.mmrl",
    "com.fox2code.mmm",
    "org.lsposed.manager",
    "org.lsposed.lspd",
    "org.meowcat.edxposed.manager",
    "de.robv.android.xposed.installer",
    "com.solohsu.android.edxp.manager",
    "com.koushikdutta.superuser",
    "eu.chainfire.supersu",
    "com.noshufou.android.su",
    "me.jsonet.jshook",
    "com.simo.fhook",
    "com.omarea.vtools",
)

private val MODS_PRIVACY_PACKAGES = setOf(
    "com.drdisagree.iconify",
    "com.xayah.databackup",
    "com.machiav3lli.backup",
    "org.adaway",
    "me.itejo443.bindhosts",
    "be.mygod.vpnhotspot",
    "com.jhc.detach",
    "ua.polodarb.gmsflags",
    "ua.polodarb.gmsflags.reborn",
    "mattecarra.accapp",
    "com.softwarebakery.drivedroid",
    "me.twrp.twrpapp",
    "james.dsp",
    "flar2.exkernelmanager",
    "com.franco.kernel",
    "com.smartpack.kernelmanager",
    "com.smartpack.busyboxinstaller",
    "id.xms.xtrakernelmanager",
    "com.rve.rvkernelmanager",
    "ccc71.st.cpu",
    "com.lybxlpsv.kernelmanager",
    "com.html6405.boefflakernelconfig",
    "com.umang96.radon",
    "com.sunilpaulmathew.debloater",
    "com.paget96.lsandroid",
    "org.fdroid.fdroid.privileged",
    "chelpus.hook",
    "com.chelpus.lackypatch",
    "com.dimonvideo.luckypatcher",
    "com.formyhm.hma",
    "org.frknkrc44.hma_oss",
    "powersaver.pro",
    "io.chaldeaprjkt.gamespace",
    "org.droidspaces.app",
    "org.droidspaces",
    "com.ravindu.droidspaces",
    "io.github.ravindu644.droidspaces",
    "com.droidspace",
    "com.droidspaces",
    "com.oasisfeng.island",
    "net.typeblog.shelter",
    "com.lbe.parallel.intl",
    "com.parallel.space.lite",
    "com.valhalla.thor",
    "com.slash.batterychargelimit",
    "com.js.nowakelock",
    "com.mrsep.ttlchanger",
    "web1n.stopapp",
    "com.byyoung.setting",
    "x1125io.initdlight",
    "ru.nsu.bobrofon.easysshfs",
    "org.nuntius35.wrongpinshutdown",
    "com.bartixxx.opflashcontrol",
    "com.gitlab.giwiniswut.rwremount",
    "ca.mudar.fairphone.peaceofmind",
    "ru.evgeniy.dpitunnel",
    "simple.reboot.com",
    "de.buttercookie.simbadroid",
    "com.zinaro.cachecleanerwidget",
    "com.corphish.nightlight.generic",
    "tk.giesecke.phoenix",
    "at.or.at.plugoffairplane",
    "eu.roggstar.luigithehunter.batterycalibrate",
    "io.github.domi04151309.powerapp",
    "eu.roggstar.getmitokens",
    "com.garyodernichts.downgrader",
    "id.kuato.diskhealth",
)

private val DETECTOR_PACKAGES = setOf(
    "icu.nullptr.applistdetector",
    "com.zhenxi.hunter",
    "io.github.vvb2060.packagehunter",
    "io.github.vvb2060.mahoshojo",
    "io.github.huskydg.memorydetector",
    "org.akanework.checker",
    "com.reveny.nativecheck",
    "icu.nullptr.nativetest",
    "io.github.rabehx.securify",
    "com.byxiaorun.detector",
    "com.kimchangyoun.rootbeerFresh.sample",
    "com.androidfung.drminfo",
    "com.atominvention.rootchecker",
    "com.joeykrim.rootcheck",
    "com.longz.detector",
    "com.anycheck.app",
    "by.sheerboy.femboydetector",
    "com.lingqing.detector",
    "com.android.nativetest",
    "com.youhu.laifu",
    "wu.Rookie.Detector",
    "wu.Zygisk.Detector",
    "com.fkjc.zcro",
    "wu.keyChain.test",
    "at.persie0.root_detection_app",
    "at.austriao.fake_gps_detector_app",
    "io.ngankbakaa.lineage.detector",
    "com.dexprotector.detector.envchecks",
    "krypton.tbsafetychecker",
    "gr.nikolasspyr.integritycheck",
    "com.henrikherzig.playintegritychecker",
    "com.thend.integritychecker",
    "com.flinkapps.safteynet",
    "com.bryancandi.knoxcheck",
    "catch_.me_.if_.you_.can_",
    "com.chiteroman",
    "com.kikyps.crackme",
    "org.matrix.demo",
    "com.rem01gaming.disclosure",
    "luna.safe.luna",
    "com.AndroLua",
    "com.detect.mt",
    "io.liankong.riskdetector",
    "com.suisho.rc",
    "com.ahmed.security_tester",
    "id.my.pjm.qbcd_okr_dvii",
)

private val DEV_TOOLS_PACKAGES = setOf(
    "bin.mt.plus",
    "com.speedsoftware.rootexplorer",
    "com.lonelycatgames.Xplore",
    "me.zhanghai.android.files",
    "org.fossify.filemanager",
    "com.amaze.filemanager",
    "berserker.android.apps.sshdroid",
    "org.connectbot",
    "com.iamaner.oneclickfreeze",
    "com.shamanland.privatescreenshots",
    "com.devolutions.remotedesktopmanager",
    "com.anydesk.anydeskandroid",
    "com.carriez.flutter_hbb",
    "com.happymod.apk",
    "com.pd.pdhelper",
    "cm.aptoide.pt",
    "com.mayank.rucky",
    "org.csploit.android",
    "whid.usb.injector",
    "de.tu_darmstadt.seemoo.nexmon",
    "remote.hid.keyboard.client",
    "de.srlabs.snoopsnitch",
    "com.hijacker",
    "su.sniff.cepter",
    "com.rk.taskmanager",
    "com.emanuelef.remote_capture",
    "com.tortel.syslog",
    "com.tester.wpswpatester",
)

private val SHIZUKU_PACKAGES = setOf(
    "moe.shizuku.privileged.api",
    "com.rosan.dhizuku",
)

private fun getAppPresetCategory(packageName: String): PresetCategory? {
    if (ROOT_MANAGERS_PACKAGES.contains(packageName) ||
        packageName.endsWith(".magisk") ||
        packageName.contains(".apatch") ||
        packageName.startsWith("org.lsposed.") ||
        packageName.contains("kernelsu") ||
        packageName.contains(".ksu") ||
        packageName.contains("xposed")
    ) {
        return PresetCategory.ROOT
    }

    if (SHIZUKU_PACKAGES.contains(packageName) || packageName.startsWith("moe.shizuku.")) {
        return PresetCategory.SHIZUKU
    }

    if (DETECTOR_PACKAGES.contains(packageName) ||
        packageName.startsWith("me.garfieldhan.") ||
        packageName.contains("chunqiu") ||
        packageName.contains("chuqniu") ||
        packageName.endsWith(".duckdetector") ||
        packageName.endsWith(".keyattestation")
    ) {
        return PresetCategory.DETECTORS
    }

    if (DEV_TOOLS_PACKAGES.contains(packageName) ||
        packageName.startsWith("bin.mt.") ||
        packageName.startsWith("com.mixplorer") ||
        packageName.startsWith("nextapp.fx") ||
        packageName.startsWith("ru.zdevs.") ||
        packageName.startsWith("com.termux") ||
        packageName.startsWith("com.offsec.") ||
        packageName.startsWith("com.ghisler.")
    ) {
        return PresetCategory.TOOLS
    }

    if (MODS_PRIVACY_PACKAGES.contains(packageName) ||
        packageName.startsWith("dev.ukanth.ufirewall") ||
        packageName.endsWith(".viper4android") ||
        packageName.endsWith(".viperfx") ||
        packageName.startsWith("xzr.") ||
        packageName.startsWith("moe.xzr.") ||
        packageName.contains(".busybox") ||
        packageName.startsWith("com.drdisagree.iconify") ||
        packageName.startsWith("com.xayah.databackup") ||
        packageName.startsWith("com.smartpack.") ||
        packageName.contains("luckypatcher") ||
        packageName.contains("droidspace") ||
        packageName.contains("droidspaces")
    ) {
        return PresetCategory.PRIVACY_MODS
    }

    return null
}

val ObscuraAppEntry.isConfigured: Boolean
    get() = extraSpoofSettings.isNotEmpty() || extraRestrictedGids.isNotEmpty() ||
            isHidden || isLauncherHidden || isIsolated || isPlayStoreDetached ||
            scopeMode != ObscuraManager.SCOPE_MODE_DISABLED || scopeList.isNotEmpty() ||
            restrictInternet || restrictStorage || forceDataIsolation ||
            spoofAdb || spoofDevOptions || spoofWirelessDebug || spoofPkgVerifier ||
            spoofUsbVerify || spoofAccessibility

class ObscuraAppSettings : SettingsPreferenceFragment() {

    private val reloadTrigger = mutableStateOf(0)
    private val mutationMutex = Mutex()

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) performExport(uri)
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle(R.string.obscura_backup_menu_import)
                .setMessage(R.string.obscura_import_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.obscura_backup_menu_import) { _, _ -> performImport(uri) }
                .show()
        }
    }

    private fun readTextFromUri(uri: Uri): String {
        val input = requireContext().contentResolver.openInputStream(uri)
            ?: error("Unable to open backup")
        return input.bufferedReader(Charsets.UTF_8).use { reader ->
            val text = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                require(text.length + count <= 1024 * 1024) { "Backup is too large" }
                text.append(buffer, 0, count)
            }
            text.toString()
        }
    }

    private fun performExport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val success = withContext(Dispatchers.IO) {
                mutationMutex.withLock {
                    runCatching {
                        val manager = context.getSystemService(ObscuraManager::class.java)
                            ?: error("Obscura is unavailable")
                        val config = manager.config
                        val formatted = JSONObject(config).toString(2).toByteArray(Charsets.UTF_8)
                        val output = context.contentResolver.openOutputStream(uri, "wt")
                            ?: error("Unable to open destination")
                        output.use { it.write(formatted) }
                    }.isSuccess
                }
            }
            if (isAdded) {
                Toast.makeText(
                    context,
                    if (success) R.string.obscura_backup_export_success else R.string.obscura_backup_export_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun performImport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val success = withContext(Dispatchers.IO) {
                mutationMutex.withLock {
                    runCatching {
                        val manager = context.getSystemService(ObscuraManager::class.java)
                            ?: error("Obscura is unavailable")
                        manager.importConfig(readTextFromUri(uri))
                    }.isSuccess
                }
            }
            if (success) reloadTrigger.value += 1
            if (isAdded) {
                Toast.makeText(
                    context,
                    if (success) R.string.obscura_backup_import_success else R.string.obscura_backup_import_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.obscura_title)
        setHasOptionsMenu(true)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        val importItem = menu.add(0, 1, 0, R.string.obscura_backup_menu_import)
        importItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)

        val exportItem = menu.add(0, 2, 0, R.string.obscura_backup_menu_export)
        exportItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            1 -> {
                importLauncher.launch(arrayOf("application/json", "*/*"))
                true
            }
            2 -> {
                exportLauncher.launch("obscura_backup.json")
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun getMetricsCategory() = MetricsProto.MetricsEvent.VIEW_UNKNOWN

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            SettingsTheme {
                ObscuraAppSettingsContent(
                    context = requireContext(),
                    reloadKey = reloadTrigger.value,
                    saveMutex = mutationMutex,
                )
            }
        }
    }
}

@Composable
private fun ObscuraAppSettingsContent(
    context: Context,
    reloadKey: Int = 0,
    saveMutex: Mutex,
) {
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showSystemApps by rememberSaveable { mutableStateOf(false) }
    var filterConfiguredOnly by rememberSaveable { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedAppPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var allApps by remember { mutableStateOf<List<ObscuraAppEntry>>(emptyList()) }

    val obscuraManager = remember {
        context.getSystemService(Context.OBSCURA_SERVICE) as? ObscuraManager
    }

    fun saveEntry(entry: ObscuraAppEntry) {
        val previous = allApps.firstOrNull { it.packageName == entry.packageName }
        if (previous == entry) return
        allApps = allApps.map { if (it.packageName == entry.packageName) entry else it }
        if (obscuraManager == null) return
        scope.launch {
            try {
                saveMutex.withLock {
                    withContext(Dispatchers.IO) {
                        val gids = entry.extraRestrictedGids.toMutableList()
                        if (entry.restrictInternet) gids.add(ObscuraManager.GID_INET)
                        if (entry.restrictStorage) gids.addAll(ObscuraManager.STORAGE_GIDS.toList())
                        val spoofs = buildList {
                            addAll(entry.extraSpoofSettings)
                            if (entry.spoofAdb) add("adb_enabled")
                            if (entry.spoofDevOptions) add("development_settings_enabled")
                            if (entry.spoofWirelessDebug) add("adb_wifi_enabled")
                            if (entry.spoofPkgVerifier) add("package_verifier_user_consent")
                            if (entry.spoofUsbVerify) add("verify_apps_over_usb")
                            if (entry.spoofAccessibility) add("accessibility_enabled")
                        }
                        obscuraManager.setAppConfig(
                            entry.packageName,
                            entry.isHidden,
                            entry.isLauncherHidden,
                            entry.isPlayStoreDetached,
                            entry.isIsolated,
                            gids.toIntArray(),
                            entry.forceDataIsolation,
                            entry.scopeMode,
                            entry.scopeList.toList(),
                            spoofs,
                        )

                        forceStopPackage(context, entry.packageName)
                        if (previous?.isHidden != entry.isHidden ||
                            previous?.isLauncherHidden != entry.isLauncherHidden
                        ) {
                            forceStopDefaultLauncher(context)
                        }
                        if (previous?.isPlayStoreDetached != entry.isPlayStoreDetached ||
                            previous?.isHidden != entry.isHidden
                        ) {
                            forceStopPackage(context, "com.android.vending")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Obscura", "Unable to save app configuration", e)
                refreshKey += 1
                Toast.makeText(context, R.string.obscura_save_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(reloadKey, refreshKey) {
        isLoading = true
        try {
            val installed = withContext(Dispatchers.IO) {
                saveMutex.withLock {
                    checkNotNull(obscuraManager) { "Obscura is unavailable" }
                    val pm = context.packageManager
                    val config = JSONObject(obscuraManager.config)

                    fun packageSet(key: String): Set<String> {
                        val values = config.optJSONArray(key) ?: return emptySet()
                        return (0 until values.length()).map { values.getString(it) }.toSet()
                    }

                    fun packageList(key: String, pkg: String): Set<String> {
                        val values = config.optJSONObject(key)?.optJSONArray(pkg) ?: return emptySet()
                        return (0 until values.length()).map { values.getString(it) }.toSet()
                    }

                    val hidden = packageSet("hidden_pkgs")
                    val launcherHidden = packageSet("launcher_hidden_pkgs")
                    val detached = packageSet("detached_pkgs")
                    val isolated = packageSet("isolated_pkgs")
                    val dataIsolation = packageSet("data_isolation_pkgs")

                    pm.getInstalledApplications(PackageManager.GET_META_DATA)
                        .map { app ->
                            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM != 0) &&
                                    (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP == 0)
                            val scopeMode = config.optJSONObject("app_scope_modes")
                                ?.optInt(app.packageName, ObscuraManager.SCOPE_MODE_DISABLED)
                                ?: ObscuraManager.SCOPE_MODE_DISABLED
                            val scopeList = packageList("app_scope_lists", app.packageName)
                            val enabledSpoofs = packageList("spoof_settings_map", app.packageName)
                            val gids = config.optJSONObject("gid_restrictions")
                                ?.optJSONArray(app.packageName)
                            val restrictedGids = gids?.let { values ->
                                (0 until values.length()).map { values.getInt(it) }.toSet()
                            }.orEmpty()

                            ObscuraAppEntry(
                                packageName = app.packageName,
                                label = runCatching { app.loadLabel(pm).toString() }
                                    .getOrDefault(app.packageName),
                                icon = runCatching { app.loadIcon(pm) }.getOrNull(),
                                isSystem = isSystem,
                                isHidden = app.packageName in hidden,
                                isLauncherHidden = app.packageName in launcherHidden,
                                isIsolated = app.packageName in isolated,
                                isPlayStoreDetached = app.packageName in detached,
                                scopeMode = scopeMode,
                                scopeList = scopeList,
                                restrictInternet = ObscuraManager.GID_INET in restrictedGids,
                                restrictStorage = restrictedGids.any { it in ObscuraManager.STORAGE_GIDS },
                                forceDataIsolation = app.packageName in dataIsolation,
                                spoofAdb = enabledSpoofs.contains("adb_enabled"),
                                spoofDevOptions = enabledSpoofs.contains("development_settings_enabled"),
                                spoofWirelessDebug = enabledSpoofs.contains("adb_wifi_enabled"),
                                spoofPkgVerifier = enabledSpoofs.contains("package_verifier_user_consent"),
                                spoofUsbVerify = enabledSpoofs.contains("verify_apps_over_usb"),
                                spoofAccessibility = enabledSpoofs.contains("accessibility_enabled"),
                                extraSpoofSettings = enabledSpoofs - setOf(
                                    "adb_enabled",
                                    "development_settings_enabled",
                                    "adb_wifi_enabled",
                                    "package_verifier_user_consent",
                                    "verify_apps_over_usb",
                                    "accessibility_enabled",
                                ),
                                extraRestrictedGids = restrictedGids -
                                    (ObscuraManager.STORAGE_GIDS.toSet() + ObscuraManager.GID_INET),
                            )
                        }
                        .filter { entry ->
                            !entry.isSystem || entry.isConfigured ||
                                EXCLUDED_SUFFIXES.none { entry.packageName.contains(it) }
                        }
                        .sortedWith(compareBy(
                            { !it.isConfigured },
                            { it.isSystem },
                            { it.label.lowercase() }
                        ))
                }
            }
            allApps = installed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Obscura", "Unable to load app configuration", e)
            Toast.makeText(context, R.string.obscura_load_failed, Toast.LENGTH_LONG).show()
        } finally {
            isLoading = false
        }
    }

    val selectedApp = allApps.find { it.packageName == selectedAppPackage }

    Crossfade(targetState = selectedApp != null, label = "ScreenTransition") { inDetailScreen ->
        if (inDetailScreen && selectedApp != null) {
            BackHandler { selectedAppPackage = null }
            ObscuraAppDetailScreen(
                app = selectedApp,
                allApps = allApps,
                onBack = { selectedAppPackage = null },
                onUpdate = { updated -> if (!isLoading) saveEntry(updated) },
            )
        } else {
            ObscuraAppListScreen(
                allApps = allApps,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                showSystemApps = showSystemApps,
                onToggleShowSystemApps = { showSystemApps = !showSystemApps },
                filterConfiguredOnly = filterConfiguredOnly,
                onToggleFilterConfiguredOnly = { filterConfiguredOnly = !filterConfiguredOnly },
                isLoading = isLoading,
                onSelectApp = { selectedAppPackage = it.packageName },
            )
        }
    }
}

@Composable
private fun ObscuraAppListScreen(
    allApps: List<ObscuraAppEntry>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    showSystemApps: Boolean,
    onToggleShowSystemApps: () -> Unit,
    filterConfiguredOnly: Boolean,
    onToggleFilterConfiguredOnly: () -> Unit,
    isLoading: Boolean,
    onSelectApp: (ObscuraAppEntry) -> Unit,
) {
    val filteredApps = remember(searchQuery, allApps, showSystemApps, filterConfiguredOnly) {
        val query = searchQuery.trim().lowercase()
        allApps.filter { app ->
            if (!showSystemApps && app.isSystem && !app.isConfigured) {
                return@filter false
            }
            if (filterConfiguredOnly && !app.isConfigured) {
                return@filter false
            }
            if (query.isNotEmpty() && !app.label.lowercase().contains(query) && !app.packageName.lowercase().contains(query)) {
                return@filter false
            }
            true
        }
    }

    val activeCount = allApps.count { it.isConfigured }
    val scopedCount = allApps.count { it.scopeMode != ObscuraManager.SCOPE_MODE_DISABLED }
    val hiddenCount = allApps.count { it.isHidden || it.isLauncherHidden }

    Scaffold(containerColor = Color.Transparent) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.obscura_hero_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (activeCount == 0) {
                                    stringResource(R.string.obscura_hero_none)
                                } else {
                                    stringResource(R.string.obscura_hero_summary, activeCount, scopedCount, hiddenCount)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                AppPickerSearchField(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = showSystemApps,
                        onClick = onToggleShowSystemApps,
                        label = {
                            Text(
                                stringResource(R.string.obscura_filter_system_apps),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        leadingIcon = if (showSystemApps) {
                            { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                        } else null,
                    )
                    FilterChip(
                        selected = filterConfiguredOnly,
                        onClick = onToggleFilterConfiguredOnly,
                        label = {
                            Text(
                                stringResource(R.string.obscura_filter_configured, activeCount),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        leadingIcon = if (filterConfiguredOnly) {
                            { Icon(Icons.Default.FilterList, null, modifier = Modifier.size(16.dp)) }
                        } else null,
                    )
                }
            }

            when {
                isLoading -> item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                }
                filteredApps.isEmpty() -> item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.obscura_no_matching_apps),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> items(filteredApps, key = { it.packageName }) { app ->
                    ObscuraAppListItem(
                        entry = app,
                        onClick = { onSelectApp(app) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ObscuraAppListItem(
    entry: ObscuraAppEntry,
    onClick: () -> Unit,
) {
    val isScoped = entry.scopeMode != ObscuraManager.SCOPE_MODE_DISABLED
    val hasSpoof = entry.spoofAdb || entry.spoofDevOptions || entry.spoofWirelessDebug
            || entry.spoofPkgVerifier || entry.spoofUsbVerify || entry.spoofAccessibility
    val isProtected = isScoped || entry.isIsolated || entry.isHidden || entry.isLauncherHidden || entry.isPlayStoreDetached || hasSpoof

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (isProtected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconBitmap = remember(entry.packageName) {
                runCatching { entry.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
            }
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (isProtected) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isScoped) {
                            val modeLabel = if (entry.scopeMode == ObscuraManager.SCOPE_MODE_BLACKLIST) {
                                stringResource(R.string.obscura_badge_blacklist, entry.scopeList.size)
                            } else {
                                stringResource(R.string.obscura_badge_whitelist, entry.scopeList.size)
                            }
                            StatusBadge(text = modeLabel, color = MaterialTheme.colorScheme.primary)
                        }
                        if (entry.isIsolated) {
                            StatusBadge(
                                text = stringResource(R.string.obscura_badge_isolated),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (entry.isPlayStoreDetached) {
                            StatusBadge(
                                text = stringResource(R.string.obscura_badge_detached),
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        if (hasSpoof) {
                            StatusBadge(
                                text = stringResource(R.string.obscura_badge_spoofed),
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        if (entry.isHidden) {
                            StatusBadge(
                                text = stringResource(R.string.obscura_badge_hidden),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (entry.isLauncherHidden && !entry.isHidden) {
                            StatusBadge(
                                text = stringResource(R.string.obscura_badge_launcher_hidden),
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }

            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.18f),
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ObscuraAppDetailScreen(
    app: ObscuraAppEntry,
    allApps: List<ObscuraAppEntry>,
    onBack: () -> Unit,
    onUpdate: (ObscuraAppEntry) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.obscura_saved)

    var expandScope by rememberSaveable { mutableStateOf(false) }
    var expandIsolation by rememberSaveable { mutableStateOf(false) }
    var expandSpoof by rememberSaveable { mutableStateOf(false) }
    var expandVisibility by rememberSaveable { mutableStateOf(false) }
    var showAppPicker by rememberSaveable { mutableStateOf(false) }
    var showPresetSheet by rememberSaveable { mutableStateOf(false) }
    var showRestartDialog by rememberSaveable { mutableStateOf(false) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var scopeSearchQuery by rememberSaveable { mutableStateOf("") }

    val otherApps = remember(allApps, app.packageName) {
        allApps.filter { it.packageName != app.packageName }
    }
    val filteredOtherApps = remember(otherApps, scopeSearchQuery) {
        val query = scopeSearchQuery.trim().lowercase()
        otherApps.filter {
            query.isEmpty() || it.label.lowercase().contains(query) || it.packageName.lowercase().contains(query)
        }
    }

    val update: (ObscuraAppEntry) -> Unit = { updated ->
        onUpdate(updated)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(savedMessage, duration = SnackbarDuration.Short)
        }
    }

    val modeLabel = when (app.scopeMode) {
        ObscuraManager.SCOPE_MODE_BLACKLIST -> stringResource(R.string.obscura_mode_blacklist)
        ObscuraManager.SCOPE_MODE_WHITELIST -> stringResource(R.string.obscura_mode_whitelist)
        else -> stringResource(R.string.obscura_mode_disabled)
    }
    val scopeSummary = if (app.scopeMode == ObscuraManager.SCOPE_MODE_DISABLED) {
        modeLabel
    } else {
        stringResource(R.string.obscura_summary_scope, modeLabel, app.scopeList.size)
    }

    val isolationOn = listOf(app.restrictInternet, app.restrictStorage, app.forceDataIsolation).count { it }
    val isolationSummary = if (!app.isIsolated) {
        stringResource(R.string.obscura_summary_off)
    } else {
        stringResource(R.string.obscura_summary_count, isolationOn, 3)
    }

    val spoofStates = listOf(
        app.spoofAdb, app.spoofDevOptions, app.spoofWirelessDebug,
        app.spoofPkgVerifier, app.spoofUsbVerify, app.spoofAccessibility,
    )
    val spoofOn = spoofStates.count { it }
    val spoofSummary = stringResource(R.string.obscura_summary_count, spoofOn, spoofStates.size)

    val visibilityOn = listOf(app.isHidden, app.isLauncherHidden, app.isPlayStoreDetached).count { it }
    val visibilitySummary = stringResource(R.string.obscura_summary_count, visibilityOn, 3)

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.obscura_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val iconBitmap = remember(app.packageName) {
                            runCatching { app.icon?.toBitmap(128, 128)?.asImageBitmap() }.getOrNull()
                        }
                        if (iconBitmap != null) {
                            Image(
                                bitmap = iconBitmap,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (app.isSystem) {
                                    stringResource(R.string.obscura_system_application)
                                } else {
                                    stringResource(R.string.obscura_user_installed)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (app.isSystem) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (app.isHidden || app.isLauncherHidden) {
                            Button(
                                onClick = { launchApp(context, app.packageName) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.obscura_launch_app))
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                forceStopPackage(context, app.packageName)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.obscura_force_stopped, app.label),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(stringResource(R.string.obscura_force_stop))
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showResetDialog = true },
                enabled = app.isConfigured,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(stringResource(R.string.obscura_reset_app))
            }

            CollapsibleSection(
                title = stringResource(R.string.obscura_scope_title),
                summary = scopeSummary,
                expanded = expandScope,
                onToggle = { expandScope = !expandScope },
            ) {
                val modes = listOf(
                    ObscuraManager.SCOPE_MODE_DISABLED to R.string.obscura_mode_disabled,
                    ObscuraManager.SCOPE_MODE_BLACKLIST to R.string.obscura_mode_blacklist,
                    ObscuraManager.SCOPE_MODE_WHITELIST to R.string.obscura_mode_whitelist,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, (mode, labelRes) ->
                        SegmentedButton(
                            selected = app.scopeMode == mode,
                            onClick = { update(app.copy(scopeMode = mode)) },
                            shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                        ) {
                            Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (app.scopeMode != ObscuraManager.SCOPE_MODE_DISABLED) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (app.scopeMode == ObscuraManager.SCOPE_MODE_BLACKLIST) {
                            stringResource(R.string.obscura_scope_desc_blacklist, app.scopeList.size, app.label)
                        } else {
                            stringResource(R.string.obscura_scope_desc_whitelist, app.scopeList.size, app.label)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showPresetSheet = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.Shield, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.obscura_preset_button),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        OutlinedButton(
                            onClick = { showAppPicker = !showAppPicker },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.Tune, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (showAppPicker) {
                                    stringResource(R.string.obscura_hide_scope_picker)
                                } else {
                                    stringResource(R.string.obscura_configure_scope, app.scopeList.size)
                                },
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = {
                                val userPkgs = otherApps.filter { !it.isSystem }.map { it.packageName }.toSet()
                                update(app.copy(scopeList = userPkgs))
                            },
                        ) {
                            Text(stringResource(R.string.obscura_add_all_user_apps))
                        }
                        if (app.scopeList.isNotEmpty()) {
                            TextButton(onClick = { update(app.copy(scopeList = emptySet())) }) {
                                Text(stringResource(R.string.obscura_clear))
                            }
                        }
                    }

                    AnimatedVisibility(visible = showAppPicker) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppPickerSearchField(
                                query = scopeSearchQuery,
                                onQueryChange = { scopeSearchQuery = it },
                            )
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp),
                            ) {
                                items(filteredOtherApps, key = { it.packageName }) { targetApp ->
                                    val isChecked = app.scopeList.contains(targetApp.packageName)
                                    ListItem(
                                        headlineContent = {
                                            Text(
                                                targetApp.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        supportingContent = {
                                            Text(
                                                targetApp.packageName,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        leadingContent = {
                                            Checkbox(checked = isChecked, onCheckedChange = null)
                                        },
                                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                        modifier = Modifier.clickable {
                                            val newSet = if (isChecked) {
                                                app.scopeList - targetApp.packageName
                                            } else {
                                                app.scopeList + targetApp.packageName
                                            }
                                            update(app.copy(scopeList = newSet))
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            CollapsibleSection(
                title = stringResource(R.string.obscura_isolation_title),
                summary = isolationSummary,
                expanded = expandIsolation,
                onToggle = { expandIsolation = !expandIsolation },
            ) {
                SwitchRow(
                    icon = Icons.Default.Shield,
                    title = stringResource(R.string.obscura_master_isolation),
                    supporting = stringResource(R.string.obscura_master_isolation_desc),
                    checked = app.isIsolated,
                    onCheckedChange = { update(app.copy(isIsolated = it)) },
                )
                AnimatedVisibility(visible = app.isIsolated) {
                    Column {
                        SwitchRow(
                            icon = Icons.Default.Public,
                            title = stringResource(R.string.obscura_restrict_internet),
                            supporting = stringResource(R.string.obscura_restrict_internet_desc),
                            checked = app.restrictInternet,
                            onCheckedChange = { update(app.copy(restrictInternet = it)) },
                        )
                        SwitchRow(
                            icon = Icons.Default.Storage,
                            title = stringResource(R.string.obscura_restrict_storage),
                            supporting = stringResource(R.string.obscura_restrict_storage_desc),
                            checked = app.restrictStorage,
                            onCheckedChange = { update(app.copy(restrictStorage = it)) },
                        )
                        SwitchRow(
                            icon = Icons.Default.Security,
                            title = stringResource(R.string.obscura_force_data_isolation),
                            supporting = stringResource(R.string.obscura_force_data_isolation_desc),
                            checked = app.forceDataIsolation,
                            onCheckedChange = { update(app.copy(forceDataIsolation = it)) },
                        )
                    }
                }
            }

            CollapsibleSection(
                title = stringResource(R.string.obscura_spoof_title),
                summary = spoofSummary,
                expanded = expandSpoof,
                onToggle = { expandSpoof = !expandSpoof },
            ) {
                val allEnabled = spoofStates.all { it }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = {
                            val toggleTo = !allEnabled
                            update(
                                app.copy(
                                    spoofAdb = toggleTo,
                                    spoofDevOptions = toggleTo,
                                    spoofWirelessDebug = toggleTo,
                                    spoofPkgVerifier = toggleTo,
                                    spoofUsbVerify = toggleTo,
                                    spoofAccessibility = toggleTo,
                                )
                            )
                        },
                    ) {
                        Text(stringResource(R.string.obscura_toggle_all_spoofs))
                    }
                }
                SwitchRow(
                    icon = Icons.Default.Code,
                    title = stringResource(R.string.obscura_spoof_adb),
                    checked = app.spoofAdb,
                    onCheckedChange = { update(app.copy(spoofAdb = it)) },
                )
                SwitchRow(
                    icon = Icons.Default.Tune,
                    title = stringResource(R.string.obscura_spoof_dev_options),
                    checked = app.spoofDevOptions,
                    onCheckedChange = { update(app.copy(spoofDevOptions = it)) },
                )
                SwitchRow(
                    icon = Icons.Default.Code,
                    title = stringResource(R.string.obscura_spoof_wireless_debug),
                    checked = app.spoofWirelessDebug,
                    onCheckedChange = { update(app.copy(spoofWirelessDebug = it)) },
                )
                SwitchRow(
                    icon = Icons.Default.Security,
                    title = stringResource(R.string.obscura_spoof_pkg_verifier),
                    checked = app.spoofPkgVerifier,
                    onCheckedChange = { update(app.copy(spoofPkgVerifier = it)) },
                )
                SwitchRow(
                    icon = Icons.Default.Security,
                    title = stringResource(R.string.obscura_spoof_usb_verify),
                    checked = app.spoofUsbVerify,
                    onCheckedChange = { update(app.copy(spoofUsbVerify = it)) },
                )
                SwitchRow(
                    icon = Icons.Default.Security,
                    title = stringResource(R.string.obscura_spoof_accessibility),
                    checked = app.spoofAccessibility,
                    onCheckedChange = { update(app.copy(spoofAccessibility = it)) },
                )
            }

            CollapsibleSection(
                title = stringResource(R.string.obscura_visibility_title),
                summary = visibilitySummary,
                expanded = expandVisibility,
                onToggle = { expandVisibility = !expandVisibility },
            ) {
                SwitchRow(
                    icon = Icons.Default.VisibilityOff,
                    title = stringResource(R.string.obscura_hide_launcher),
                    supporting = if (app.isHidden) {
                        stringResource(R.string.obscura_included_in_global)
                    } else {
                        stringResource(R.string.obscura_hide_launcher_desc)
                    },
                    checked = app.isHidden || app.isLauncherHidden,
                    enabled = !app.isHidden,
                    onCheckedChange = { update(app.copy(isLauncherHidden = it)) },
                )
                SwitchRow(
                    icon = Icons.Default.PlayArrow,
                    title = stringResource(R.string.obscura_detach_playstore),
                    supporting = if (app.isHidden) {
                        stringResource(R.string.obscura_included_in_global)
                    } else {
                        stringResource(R.string.obscura_detach_playstore_desc)
                    },
                    checked = app.isHidden || app.isPlayStoreDetached,
                    enabled = !app.isHidden,
                    onCheckedChange = { newState ->
                        if (!newState && app.isPlayStoreDetached) {
                            update(app.copy(isPlayStoreDetached = false))
                            showRestartDialog = true
                        } else {
                            update(app.copy(isPlayStoreDetached = newState))
                        }
                    },
                )
                SwitchRow(
                    icon = Icons.Default.Lock,
                    title = stringResource(R.string.obscura_hide_global),
                    supporting = stringResource(R.string.obscura_hide_global_desc),
                    checked = app.isHidden,
                    onCheckedChange = { newState ->
                        if (!newState && app.isHidden) {
                            update(app.copy(isHidden = false))
                            showRestartDialog = true
                        } else {
                            update(app.copy(isHidden = newState))
                        }
                    },
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showPresetSheet) {
        PresetBottomSheet(
            otherApps = otherApps,
            currentScope = app.scopeList,
            onDismiss = { showPresetSheet = false },
            onApply = { selected -> update(app.copy(scopeList = app.scopeList + selected)) },
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.obscura_reset_app)) },
            text = { Text(stringResource(R.string.obscura_reset_app_message, app.label)) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onUpdate(ObscuraAppEntry(app.packageName, app.label, app.icon, app.isSystem))
                        if (app.isHidden || app.isPlayStoreDetached) showRestartDialog = true
                    },
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(R.string.obscura_reset_app))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showResetDialog = false },
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showRestartDialog) {
        AlertDialog(
            onDismissRequest = { showRestartDialog = false },
            icon = {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.obscura_reboot_dialog_title),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = { Text(stringResource(R.string.obscura_reboot_dialog_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showRestartDialog = false
                        rebootDevice(context)
                    },
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(R.string.obscura_reboot_dialog_button_now))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showRestartDialog = false },
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(R.string.obscura_reboot_dialog_button_later))
                }
            },
        )
    }
}

@Composable
private fun CollapsibleSection(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column {
            ListItem(
                headlineContent = {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                },
                supportingContent = {
                    Text(summary, style = MaterialTheme.typography.bodySmall)
                },
                trailingContent = {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(onClick = onToggle),
            )
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    supporting: String? = null,
    enabled: Boolean = true,
) {
    val supportingSlot: (@Composable () -> Unit)? = if (supporting != null) {
        { Text(supporting, style = MaterialTheme.typography.bodySmall) }
    } else {
        null
    }

    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.bodyMedium) },
        supportingContent = supportingSlot,
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
    )
}

private fun getDefaultLauncher(context: Context): String {
    val roleManager = context.getSystemService(RoleManager::class.java)
    return roleManager?.getRoleHolders(RoleManager.ROLE_HOME)?.firstOrNull() ?: ""
}

private fun forceStopDefaultLauncher(context: Context) {
    try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val launcher = getDefaultLauncher(context)
        if (launcher.isNotEmpty()) {
            am.forceStopPackageAsUser(launcher, context.userId)
        }
    } catch (e: Exception) {
        Log.e("Obscura", "Error force stopping launcher", e)
    }
}

private fun forceStopPackage(context: Context, packageName: String) {
    try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        am.forceStopPackageAsUser(packageName, context.userId)
    } catch (e: Exception) {
        Log.e("Obscura", "Error force stopping $packageName", e)
    }
}

private fun launchApp(context: Context, packageName: String) {
    try {
        val obscuraManager = context.getSystemService(Context.OBSCURA_SERVICE) as? ObscuraManager
        obscuraManager?.launchHiddenApp(packageName)
    } catch (e: Exception) {
        Log.e("Obscura", "Error launching $packageName", e)
    }
}

private fun rebootDevice(context: Context) {
    try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.reboot(null)
    } catch (e: Exception) {
        Log.e("Obscura", "Error rebooting device", e)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetBottomSheet(
    otherApps: List<ObscuraAppEntry>,
    currentScope: Set<String>,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val presetMatchedApps = remember(otherApps) {
        otherApps.mapNotNull { app ->
            getAppPresetCategory(app.packageName)?.let { app to it }
        }
    }

    var selectedCategory by rememberSaveable { mutableStateOf(PresetCategory.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val selectedPackages = remember {
        mutableStateListOf<String>().apply {
            addAll(presetMatchedApps.map { it.first.packageName }.filterNot { currentScope.contains(it) })
        }
    }

    val filteredApps = remember(presetMatchedApps, selectedCategory, searchQuery) {
        val query = searchQuery.trim().lowercase()
        presetMatchedApps.filter { (app, cat) ->
            (selectedCategory == PresetCategory.ALL || cat == selectedCategory) &&
                (query.isEmpty() || app.label.lowercase().contains(query) || app.packageName.lowercase().contains(query))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        if (presetMatchedApps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.obscura_presets_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@ModalBottomSheet
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.obscura_presets_detected, presetMatchedApps.size),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            AppPickerSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(PresetCategory.values().toList()) { cat ->
                    val count = if (cat == PresetCategory.ALL) {
                        presetMatchedApps.size
                    } else {
                        presetMatchedApps.count { it.second == cat }
                    }
                    if (cat == PresetCategory.ALL || count > 0) {
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = {
                                Text(
                                    stringResource(R.string.obscura_cat_with_count, stringResource(cat.labelRes), count),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.obscura_selected_count, selectedPackages.size),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row {
                    TextButton(onClick = {
                        filteredApps.map { it.first.packageName }.forEach {
                            if (!selectedPackages.contains(it)) selectedPackages.add(it)
                        }
                    }) {
                        Text(stringResource(R.string.obscura_select_all))
                    }
                    TextButton(onClick = {
                        selectedPackages.removeAll(filteredApps.map { it.first.packageName }.toSet())
                    }) {
                        Text(stringResource(R.string.obscura_deselect_all))
                    }
                }
            }

            HorizontalDivider()

            if (filteredApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.obscura_no_apps_match_filter),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(filteredApps, key = { it.first.packageName }) { (targetApp, category) ->
                        val isChecked = selectedPackages.contains(targetApp.packageName)
                        ListItem(
                            headlineContent = {
                                Text(targetApp.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Text(targetApp.packageName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            leadingContent = {
                                Checkbox(checked = isChecked, onCheckedChange = null)
                            },
                            trailingContent = {
                                Text(
                                    stringResource(category.shortRes),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                if (isChecked) {
                                    selectedPackages.remove(targetApp.packageName)
                                } else {
                                    selectedPackages.add(targetApp.packageName)
                                }
                            },
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onApply(selectedPackages.toSet())
                    onDismiss()
                },
                enabled = selectedPackages.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(stringResource(R.string.obscura_add_selected, selectedPackages.size))
            }
        }
    }
}

@Composable
private fun AppPickerSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.obscura_search_apps_hint),
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(20.dp),
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        Icons.Default.Clear,
                        contentDescription = stringResource(R.string.obscura_clear),
                    )
                }
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    )
}
