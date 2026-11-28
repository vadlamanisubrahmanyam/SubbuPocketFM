package com.subbu.pocketwave.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.StationEntity
import com.subbu.pocketwave.ui.theme.LocalRadio

private enum class Screen(val label: String, val icon: ImageVector) {
    TUNER("Tuner", Icons.Filled.Radio),
    STATIONS("Stations", Icons.Filled.Star),
    SEARCH("Search", Icons.Filled.Search),
    MORE("More", Icons.Filled.MoreHoriz),
}

@Composable
fun AppRoot(vm: MainViewModel) {
    val colors = LocalRadio.current
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf(Screen.TUNER) }
    var nowPlaying by remember { mutableStateOf(false) }
    var bands by remember { mutableStateOf(false) }
    var alarmFor by remember { mutableStateOf<StationEntity?>(null) }
    var alarm by remember { mutableStateOf(false) }
    var eq by remember { mutableStateOf(false) }
    var scanDismissed by remember { mutableStateOf(true) }
    var pendingScan by remember { mutableStateOf<Pair<Band, Boolean>?>(null) }
    val scan by vm.scan.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) {
        vm.needExactAlarm.collect {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
                    )
                }
            }
        }
    }

    // Notifications are needed for the lock-screen player on Android 13+.
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingScan?.let { (b, first) -> vm.startScan(b, first); scanDismissed = false }
        pendingScan = null
    }

    val recording by vm.recording.collectAsStateWithLifecycle()
    var confirmExit by remember { mutableStateOf(false) }
    fun doExit() {
        nowPlaying = false
        vm.exit { (context as? android.app.Activity)?.finishAndRemoveTask() }
    }
    // Ask first only when quitting would cut a recording short.
    val onExit: () -> Unit = { if (recording) confirmExit = true else doExit() }

    fun scan(b: Band, firstRun: Boolean = false) {
        if (vm.locationPermissionUseful() && b != Band.SW && b != Band.WEB) {
            pendingScan = b to firstRun
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        } else {
            vm.startScan(b, firstRun)
            scanDismissed = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp || (maxWidth >= 600.dp && maxWidth > maxHeight)
        val shortScreen = maxHeight < 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            containerColor = colors.bg,
            bottomBar = {
                if (!wide) {
                    NavigationBar(containerColor = colors.bg) {
                        Screen.entries.forEach { t ->
                            NavigationBarItem(
                                selected = tab == t,
                                onClick = { tab = t },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = colors.onAmber, indicatorColor = colors.amber,
                                    selectedTextColor = colors.amber, unselectedIconColor = colors.muted, unselectedTextColor = colors.muted,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            val tuner: @Composable (Modifier) -> Unit = { m ->
                TunerScreen(
                    vm = vm,
                    onOpenNowPlaying = { nowPlaying = true },
                    onOpenBands = { bands = true },
                    onScan = { scan(it) },
                    onFirstRun = { scan(Band.FM, firstRun = true) },
                    onExit = onExit,
                    modifier = m,
                    compactHeight = shortScreen,
                )
            }
            if (wide) {
                // Tablets, foldables and phones in landscape: tuner left, library right.
                var side by rememberSaveable { mutableStateOf(Screen.STATIONS) }
                Row(Modifier.padding(padding).fillMaxSize()) {
                    tuner(Modifier.weight(1.1f))
                    VerticalDivider(color = colors.line)
                    Column(Modifier.weight(1f)) {
                        val sideTabs = listOf(Screen.STATIONS, Screen.SEARCH, Screen.MORE)
                        TabRow(selectedTabIndex = sideTabs.indexOf(side).coerceAtLeast(0), containerColor = colors.bg) {
                            sideTabs.forEach { t -> Tab(selected = side == t, onClick = { side = t }, text = { Text(t.label) }) }
                        }
                        when (side) {
                            Screen.SEARCH -> SearchScreen(vm, onTuned = {})
                            Screen.MORE -> MoreScreen(vm, onAlarm = { alarmFor = null; alarm = true }, onEq = { eq = true })
                            else -> StationsScreen(vm, onAdd = { side = Screen.SEARCH }, onPlayed = {})
                        }
                    }
                }
            } else {
                Box(Modifier.padding(padding).fillMaxSize()) {
                    when (tab) {
                        Screen.TUNER -> tuner(Modifier)
                        Screen.STATIONS -> StationsScreen(vm, onAdd = { tab = Screen.SEARCH }, onPlayed = { tab = Screen.TUNER })
                        Screen.SEARCH -> SearchScreen(vm, onTuned = { tab = Screen.TUNER })
                        Screen.MORE -> MoreScreen(vm, onAlarm = { alarmFor = null; alarm = true }, onEq = { eq = true })
                    }
                }
            }
        }
    }

    if (nowPlaying) NowPlayingSheet(
        vm, onDismiss = { nowPlaying = false },
        onAlarm = { st -> alarmFor = st; alarm = true },
        onEq = { eq = true },
        onExit = onExit,
    )
    if (confirmExit) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmExit = false },
        title = { Text("Stop recording and exit?") },
        text = { Text("A recording is in progress. What has been recorded so far is saved to Music/SubbuPocketWave.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { confirmExit = false; doExit() }) { Text("Stop and exit") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmExit = false }) { Text("Keep recording") } },
    )
    if (bands) BandSheet(vm, onDismiss = { bands = false })
    if (!scanDismissed && (scan.running || scan.done)) ScanSheet(vm, onDismiss = { scanDismissed = true; vm.dismissScan() })
    if (alarm) AlarmDialog(vm, alarmFor, onDismiss = { alarm = false })
    if (eq) EqDialog(vm, onDismiss = { eq = false })
}

@Suppress("unused")
private val sideWidth = Modifier.width(0.dp)
