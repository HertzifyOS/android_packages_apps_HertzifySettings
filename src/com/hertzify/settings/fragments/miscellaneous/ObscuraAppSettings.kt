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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.lifecycle.lifecycleScope
import org.json.JSONObject
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

private fun obscuraManagerOf(context: Context): ObscuraManager =
    context.getSystemService(Context.OBSCURA_SERVICE) as? ObscuraManager
        ?: error("Obscura is unavailable")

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
            android.app.AlertDialog.Builder(requireContext())
                .setTitle(R.string.obscura_backup_menu_import)
                .setMessage(R.string.obscura_import_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.obscura_backup_menu_import) { _, _ ->
                    performImport(uri)
                }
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
                        val formatted = JSONObject(obscuraManagerOf(context).config)
                            .toString(2)
                            .toByteArray(Charsets.UTF_8)
                        val output = context.contentResolver.openOutputStream(uri, "wt")
                            ?: error("Unable to open destination")
                        output.use { it.write(formatted) }
                    }.isSuccess
                }
            }
            if (isAdded) Toast.makeText(
                context,
                if (success) R.string.obscura_backup_export_success
                else R.string.obscura_backup_export_failed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun performImport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val success = withContext(Dispatchers.IO) {
                mutationMutex.withLock {
                    runCatching {
                        obscuraManagerOf(context).importConfig(readTextFromUri(uri))
                    }.isSuccess
                }
            }
            if (success) reloadTrigger.value += 1
            if (isAdded) Toast.makeText(
                context,
                if (success) R.string.obscura_backup_import_success
                else R.string.obscura_backup_import_failed,
                Toast.LENGTH_SHORT
            ).show()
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
    val listState = rememberLazyListState()

    val obscuraManager = remember {
        context.getSystemService(Context.OBSCURA_SERVICE) as? ObscuraManager
    }

    fun saveEntry(entry: ObscuraAppEntry) {
        val previous = allApps.firstOrNull { it.packageName == entry.packageName }
        if (previous == entry) return
        allApps = allApps.map { if (it.packageName == entry.packageName) entry else it }
        val manager = obscuraManager ?: return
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
                        manager.setAppConfig(
                            entry.packageName, entry.isHidden,
                            entry.isLauncherHidden, entry.isPlayStoreDetached, entry.isIsolated,
                            gids.toIntArray(), entry.forceDataIsolation, entry.scopeMode,
                            entry.scopeList.toList(), spoofs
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
                    val manager = checkNotNull(obscuraManager) { "Obscura is unavailable" }
                    val pm = context.packageManager
                    val config = JSONObject(manager.config)

                    fun packageSet(key: String): Set<String> {
                        val values = config.optJSONArray(key) ?: return emptySet()
                        return (0 until values.length()).map { values.getString(it) }.toSet()
                    }
                    fun packageList(key: String, pkg: String): Set<String> {
                        val values = config.optJSONObject(key)?.optJSONArray(pkg)
                            ?: return emptySet()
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
                                    "adb_enabled", "development_settings_enabled",
                                    "adb_wifi_enabled", "package_verifier_user_consent",
                                    "verify_apps_over_usb", "accessibility_enabled"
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
                onUpdate = { updated -> if (!isLoading) saveEntry(updated) }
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
                listState = listState,
                onSelectApp = { selectedAppPackage = it.packageName }
            )
        }
    }
}

private fun groupShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 24.dp else 4.dp
    val bottom = if (index == count - 1) 24.dp else 4.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
private fun AppIcon(app: ObscuraAppEntry, size: Int) {
    val bitmap by produceState<ImageBitmap?>(null, app.packageName, app.icon) {
        value = withContext(Dispatchers.Default) {
            runCatching { app.icon?.toBitmap(128, 128)?.asImageBitmap() }.getOrNull()
        }
    }
    val modifier = Modifier.size(size.dp).clip(RoundedCornerShape((size / 3.5f).dp))
    bitmap?.let { Image(bitmap = it, contentDescription = null, modifier = modifier) }
        ?: Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
}

@Composable
private fun AppNames(app: ObscuraAppEntry, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(app.label, style = MaterialTheme.typography.titleMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(app.packageName, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    listState: LazyListState,
    onSelectApp: (ObscuraAppEntry) -> Unit,
) {
    val filteredApps = remember(searchQuery, allApps, showSystemApps, filterConfiguredOnly) {
        val query = searchQuery.trim()
        allApps.filter { app ->
            (showSystemApps || !app.isSystem || app.isConfigured) &&
                (!filterConfiguredOnly || app.isConfigured) &&
                (query.isEmpty() || app.label.contains(query, true) || app.packageName.contains(query, true))
        }
    }
    val activeCount = remember(allApps) { allApps.count { it.isConfigured } }
    val scopedCount = remember(allApps) {
        allApps.count { it.scopeMode != ObscuraManager.SCOPE_MODE_DISABLED }
    }
    val hiddenCount = remember(allApps) { allApps.count { it.isHidden || it.isLauncherHidden } }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier.padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, null, Modifier.size(40.dp))
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(stringResource(R.string.obscura_hero_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold)
                            Text(
                                if (activeCount == 0) stringResource(R.string.obscura_hero_none)
                                else stringResource(R.string.obscura_hero_summary,
                                    activeCount, scopedCount, hiddenCount),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                AppPickerSearchField(searchQuery, onSearchQueryChange)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filterConfiguredOnly,
                        onClick = onToggleFilterConfiguredOnly,
                        label = { Text(stringResource(R.string.obscura_filter_configured, activeCount)) },
                        leadingIcon = { Icon(Icons.Default.FilterList, null, Modifier.size(16.dp)) },
                    )
                    FilterChip(
                        selected = showSystemApps,
                        onClick = onToggleShowSystemApps,
                        label = { Text(stringResource(R.string.obscura_filter_system_apps)) },
                        leadingIcon = if (showSystemApps) {
                            { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                        } else null,
                    )
                }
            }
        }
        when {
            isLoading -> item {
                Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            filteredApps.isEmpty() -> item {
                Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) {
                    Text(stringResource(R.string.obscura_no_matching_apps))
                }
            }
            else -> itemsIndexed(filteredApps, key = { _, it -> it.packageName }) { i, app ->
                ObscuraAppListItem(app, groupShape(i, filteredApps.size)) { onSelectApp(app) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObscuraAppListItem(
    entry: ObscuraAppEntry,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val hasSpoof = entry.spoofAdb || entry.spoofDevOptions || entry.spoofWirelessDebug ||
        entry.spoofPkgVerifier || entry.spoofUsbVerify || entry.spoofAccessibility

    Surface(onClick = onClick, shape = shape, color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            AppIcon(entry, 44)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                AppNames(entry)
                if (entry.isConfigured) {
                    FlowRow(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (entry.scopeMode != ObscuraManager.SCOPE_MODE_DISABLED) {
                            val res = if (entry.scopeMode == ObscuraManager.SCOPE_MODE_BLACKLIST)
                                R.string.obscura_badge_blacklist else R.string.obscura_badge_whitelist
                            StatusBadge(stringResource(res, entry.scopeList.size), colors.primary)
                        }
                        if (entry.isIsolated) StatusBadge(
                            stringResource(R.string.obscura_badge_isolated), colors.secondary)
                        if (entry.isPlayStoreDetached) StatusBadge(
                            stringResource(R.string.obscura_badge_detached), colors.tertiary)
                        if (hasSpoof) StatusBadge(
                            stringResource(R.string.obscura_badge_spoofed), colors.tertiary)
                        if (entry.isHidden) StatusBadge(
                            stringResource(R.string.obscura_badge_hidden), colors.error)
                        else if (entry.isLauncherHidden) StatusBadge(
                            stringResource(R.string.obscura_badge_launcher_hidden), colors.outline)
                    }
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.16f), shape = CircleShape) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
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
    var showScopePicker by remember { mutableStateOf(false) }
    var showRestartDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val otherApps = remember(allApps, app.packageName) {
        allApps.filter { it.packageName != app.packageName }
    }

    if (showScopePicker) {
        BackHandler { showScopePicker = false }
        ScopePickerScreen(app, otherApps, { showScopePicker = false }, onUpdate)
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection())
            .verticalScroll(scrollState)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.obscura_back))
                }
                AppIcon(app, 56)
                Spacer(Modifier.width(14.dp))
                AppNames(app, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (app.isHidden || app.isLauncherHidden) {
                    Button(onClick = { launchApp(context, app.packageName) },
                        modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.obscura_launch_app))
                    }
                }
                OutlinedButton(
                    onClick = {
                        forceStopPackage(context, app.packageName)
                        Toast.makeText(context,
                            context.getString(R.string.obscura_force_stopped, app.label),
                            Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.obscura_force_stop)) }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showResetDialog = true },
                enabled = app.isConfigured,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.obscura_reset_app)) }
        }

        Section(R.string.obscura_scope_title, R.string.obscura_scope_subtitle) {
            Surface(shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val modes = listOf(
                        ObscuraManager.SCOPE_MODE_DISABLED to R.string.obscura_mode_disabled,
                        ObscuraManager.SCOPE_MODE_BLACKLIST to R.string.obscura_mode_blacklist,
                        ObscuraManager.SCOPE_MODE_WHITELIST to R.string.obscura_mode_whitelist,
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { i, (mode, label) ->
                            SegmentedButton(
                                selected = app.scopeMode == mode,
                                onClick = { if (app.scopeMode != mode) onUpdate(app.copy(scopeMode = mode)) },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                                icon = {},
                            ) {
                                Text(
                                    text = stringResource(label),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (app.scopeMode != ObscuraManager.SCOPE_MODE_DISABLED) {
                        Text(
                            stringResource(
                                if (app.scopeMode == ObscuraManager.SCOPE_MODE_BLACKLIST)
                                    R.string.obscura_scope_desc_blacklist
                                else R.string.obscura_scope_desc_whitelist,
                                app.scopeList.size, app.label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = { showScopePicker = true },
                            modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.obscura_configure_scope, app.scopeList.size))
                        }
                    }
                }
            }
        }

        Section(R.string.obscura_isolation_title, R.string.obscura_isolation_subtitle) {
            val count = if (app.isIsolated) 4 else 1
            SwitchRow(0, count, Icons.Default.Shield, R.string.obscura_master_isolation,
                R.string.obscura_master_isolation_desc, app.isIsolated) {
                onUpdate(app.copy(isIsolated = it))
            }
            AnimatedVisibility(app.isIsolated) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SwitchRow(1, 4, Icons.Default.Public, R.string.obscura_restrict_internet,
                        R.string.obscura_restrict_internet_desc, app.restrictInternet) {
                        onUpdate(app.copy(restrictInternet = it))
                    }
                    SwitchRow(2, 4, Icons.Default.Storage, R.string.obscura_restrict_storage,
                        R.string.obscura_restrict_storage_desc, app.restrictStorage) {
                        onUpdate(app.copy(restrictStorage = it))
                    }
                    SwitchRow(3, 4, Icons.Default.Security, R.string.obscura_force_data_isolation,
                        R.string.obscura_force_data_isolation_desc, app.forceDataIsolation) {
                        onUpdate(app.copy(forceDataIsolation = it))
                    }
                }
            }
        }

        val allSpoofed = app.spoofAdb && app.spoofDevOptions && app.spoofWirelessDebug &&
            app.spoofPkgVerifier && app.spoofUsbVerify && app.spoofAccessibility

        Section(
            R.string.obscura_spoof_title,
            R.string.obscura_spoof_subtitle,
            action = {
                TextButton(onClick = {
                    val on = !allSpoofed
                    onUpdate(app.copy(spoofAdb = on, spoofDevOptions = on, spoofWirelessDebug = on,
                        spoofPkgVerifier = on, spoofUsbVerify = on, spoofAccessibility = on))
                }) {
                    Text(stringResource(
                        if (allSpoofed) R.string.obscura_disable_all
                        else R.string.obscura_enable_all))
                }
            },
        ) {
            SwitchRow(0, 6, Icons.Default.Code, R.string.obscura_spoof_adb, null,
                app.spoofAdb) { onUpdate(app.copy(spoofAdb = it)) }
            SwitchRow(1, 6, Icons.Default.Tune, R.string.obscura_spoof_dev_options, null,
                app.spoofDevOptions) { onUpdate(app.copy(spoofDevOptions = it)) }
            SwitchRow(2, 6, Icons.Default.Code, R.string.obscura_spoof_wireless_debug, null,
                app.spoofWirelessDebug) { onUpdate(app.copy(spoofWirelessDebug = it)) }
            SwitchRow(3, 6, Icons.Default.Security, R.string.obscura_spoof_pkg_verifier, null,
                app.spoofPkgVerifier) { onUpdate(app.copy(spoofPkgVerifier = it)) }
            SwitchRow(4, 6, Icons.Default.Security, R.string.obscura_spoof_usb_verify, null,
                app.spoofUsbVerify) { onUpdate(app.copy(spoofUsbVerify = it)) }
            SwitchRow(5, 6, Icons.Default.Security, R.string.obscura_spoof_accessibility, null,
                app.spoofAccessibility) { onUpdate(app.copy(spoofAccessibility = it)) }
        }

        Section(R.string.obscura_visibility_title, R.string.obscura_visibility_subtitle) {
            val global = R.string.obscura_included_in_global
            SwitchRow(0, 3, Icons.Default.VisibilityOff, R.string.obscura_hide_launcher,
                if (app.isHidden) global else R.string.obscura_hide_launcher_desc,
                app.isHidden || app.isLauncherHidden, !app.isHidden) {
                onUpdate(app.copy(isLauncherHidden = it))
            }
            SwitchRow(1, 3, Icons.Default.PlayArrow, R.string.obscura_detach_playstore,
                if (app.isHidden) global else R.string.obscura_detach_playstore_desc,
                app.isHidden || app.isPlayStoreDetached, !app.isHidden) {
                onUpdate(app.copy(isPlayStoreDetached = it))
                if (!it) showRestartDialog = true
            }
            SwitchRow(2, 3, Icons.Default.Lock, R.string.obscura_hide_global,
                R.string.obscura_hide_global_desc, app.isHidden) {
                onUpdate(app.copy(isHidden = it))
                if (!it) showRestartDialog = true
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.obscura_reset_app)) },
            text = { Text(stringResource(R.string.obscura_reset_app_message, app.label)) },
            confirmButton = {
                Button(onClick = {
                    showResetDialog = false
                    onUpdate(ObscuraAppEntry(app.packageName, app.label, app.icon, app.isSystem))
                    if (app.isHidden || app.isPlayStoreDetached) showRestartDialog = true
                }) {
                    Text(stringResource(R.string.obscura_reset_app))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    if (showRestartDialog) {
        AlertDialog(
            onDismissRequest = { showRestartDialog = false },
            icon = { Icon(Icons.Default.Warning, null) },
            title = { Text(stringResource(R.string.obscura_reboot_dialog_title)) },
            text = { Text(stringResource(R.string.obscura_reboot_dialog_message)) },
            confirmButton = {
                Button(onClick = { showRestartDialog = false; rebootDevice(context) }) {
                    Text(stringResource(R.string.obscura_reboot_dialog_button_now))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRestartDialog = false }) {
                    Text(stringResource(R.string.obscura_reboot_dialog_button_later))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScopePickerScreen(
    app: ObscuraAppEntry,
    otherApps: List<ObscuraAppEntry>,
    onBack: () -> Unit,
    onUpdate: (ObscuraAppEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showPresets by remember { mutableStateOf(false) }
    // Selected apps come first on entry; rows do not jump while ticking.
    val ordered = remember(otherApps) { otherApps.sortedBy { it.packageName !in app.scopeList } }
    val shown = remember(ordered, query) {
        ordered.filter { it.label.contains(query, true) || it.packageName.contains(query, true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "header") {
            Column(Modifier.padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.obscura_back))
                    }
                    Text(stringResource(R.string.obscura_selected_count, app.scopeList.size),
                        style = MaterialTheme.typography.titleLarge)
                }
                AppPickerSearchField(query, { query = it })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showPresets = true }) {
                        Text(stringResource(R.string.obscura_preset_button))
                    }
                    OutlinedButton(onClick = {
                        onUpdate(app.copy(scopeList = otherApps.filter { !it.isSystem }
                            .map { it.packageName }.toSet()))
                    }) { Text(stringResource(R.string.obscura_add_all_user_apps)) }
                    if (app.scopeList.isNotEmpty()) {
                        OutlinedButton(onClick = { onUpdate(app.copy(scopeList = emptySet())) }) {
                            Text(stringResource(R.string.obscura_clear))
                        }
                    }
                }
            }
        }
        itemsIndexed(shown, key = { _, it -> it.packageName }) { i, target ->
            val checked = target.packageName in app.scopeList
            Surface(shape = groupShape(i, shown.size),
                color = if (checked) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainer) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = checked, role = Role.Checkbox) { on ->
                            val list = if (on) app.scopeList + target.packageName
                            else app.scopeList - target.packageName
                            onUpdate(app.copy(scopeList = list))
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(target, 40)
                    Spacer(Modifier.width(14.dp))
                    AppNames(target, Modifier.weight(1f))
                    Checkbox(checked = checked, onCheckedChange = null)
                }
            }
        }
    }

    if (showPresets) {
        PresetPickerDialog(otherApps, app.scopeList, { showPresets = false }) {
            onUpdate(app.copy(scopeList = app.scopeList + it))
        }
    }
}

@Composable
private fun Section(
    @StringRes title: Int,
    @StringRes subtitle: Int,
    action: (@Composable () -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            Modifier.padding(start = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary)
                Text(stringResource(subtitle), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            action?.invoke()
        }
        content()
    }
}

@Composable
private fun SwitchRow(
    index: Int,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    @StringRes title: Int,
    @StringRes subtitle: Int?,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val alpha = if (enabled) 1f else 0.38f
    val colors = MaterialTheme.colorScheme
    Surface(shape = groupShape(index, count), color = colors.surfaceContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = (if (checked) colors.primary else colors.onSurfaceVariant)
                .copy(alpha = alpha))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface.copy(alpha = alpha))
                if (subtitle != null) {
                    Text(stringResource(subtitle), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant.copy(alpha = alpha))
                }
            }
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }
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

@Composable
private fun PresetPickerDialog(
    otherApps: List<ObscuraAppEntry>,
    currentScope: Set<String>,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit,
) {
    val presetMatchedApps = remember(otherApps) {
        otherApps.mapNotNull { app ->
            val cat = getAppPresetCategory(app.packageName)
            if (cat != null) app to cat else null
        }
    }

    var selectedCategory by remember { mutableStateOf(PresetCategory.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val selectedPackages = remember {
        mutableStateListOf<String>().apply {
            addAll(presetMatchedApps.map { it.first.packageName })
        }
    }

    val filteredApps = remember(presetMatchedApps, selectedCategory, searchQuery) {
        val query = searchQuery.trim().lowercase()
        presetMatchedApps.filter { (app, cat) ->
            (selectedCategory == PresetCategory.ALL || cat == selectedCategory) &&
                    (query.isEmpty() || app.label.lowercase().contains(query) || app.packageName.lowercase().contains(query))
        }
    }

    val totalMatchedCount = presetMatchedApps.size
    val currentSelectedCount = selectedPackages.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.obscura_presets_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (totalMatchedCount == 0) {
                        stringResource(R.string.obscura_presets_none_detected)
                    } else {
                        stringResource(R.string.obscura_presets_detected, totalMatchedCount)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (totalMatchedCount > 0) {
                    AppPickerSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.obscura_selected_count, currentSelectedCount),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val visiblePkgs = filteredApps.map { it.first.packageName }
                                    visiblePkgs.forEach { if (!selectedPackages.contains(it)) selectedPackages.add(it) }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    stringResource(R.string.obscura_select_all),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val visiblePkgs = filteredApps.map { it.first.packageName }.toSet()
                                    selectedPackages.removeAll(visiblePkgs)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    stringResource(R.string.obscura_deselect_all),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PresetCategory.values().forEach { cat ->
                            val catCount = if (cat == PresetCategory.ALL) totalMatchedCount
                            else presetMatchedApps.count { it.second == cat }

                            if (cat == PresetCategory.ALL || catCount > 0) {
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = {
                                        Text(
                                            stringResource(
                                                R.string.obscura_cat_with_count,
                                                stringResource(cat.labelRes),
                                                catCount
                                            ),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    if (filteredApps.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.obscura_no_apps_match_filter),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(filteredApps, key = { it.first.packageName }) { (targetApp, category) ->
                                val isChecked = selectedPackages.contains(targetApp.packageName)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (isChecked) {
                                                selectedPackages.remove(targetApp.packageName)
                                            } else {
                                                selectedPackages.add(targetApp.packageName)
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (checked) {
                                                if (!selectedPackages.contains(targetApp.packageName)) {
                                                    selectedPackages.add(targetApp.packageName)
                                                }
                                            } else {
                                                selectedPackages.remove(targetApp.packageName)
                                            }
                                        }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    val iconBitmap = remember(targetApp.packageName) {
                                        runCatching { targetApp.icon?.toBitmap(64, 64)?.asImageBitmap() }.getOrNull()
                                    }
                                    if (iconBitmap != null) {
                                        Image(
                                            bitmap = iconBitmap,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = targetApp.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = targetApp.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        color = when (category) {
                                            PresetCategory.ROOT -> MaterialTheme.colorScheme.errorContainer
                                            PresetCategory.DETECTORS -> MaterialTheme.colorScheme.tertiaryContainer
                                            PresetCategory.SHIZUKU -> MaterialTheme.colorScheme.secondaryContainer
                                            PresetCategory.TOOLS -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> MaterialTheme.colorScheme.primaryContainer
                                        },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(category.shortRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.obscura_presets_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(selectedPackages.toSet())
                    onDismiss()
                },
                enabled = totalMatchedCount > 0 && selectedPackages.isNotEmpty(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(stringResource(R.string.obscura_add_selected, selectedPackages.size))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(stringResource(R.string.obscura_cancel))
            }
        }
    )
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
