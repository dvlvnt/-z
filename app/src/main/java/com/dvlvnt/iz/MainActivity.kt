package com.dvlvnt.iz

import android.Manifest
import android.app.Application
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.dvlvnt.iz.data.Crypto
import com.dvlvnt.iz.data.Store
import com.dvlvnt.iz.svc.Live
import com.dvlvnt.iz.svc.Notifs
import com.dvlvnt.iz.svc.ShareService
import com.dvlvnt.iz.svc.WatchService
import com.dvlvnt.iz.ui.AdminPair
import com.dvlvnt.iz.ui.C
import com.dvlvnt.iz.ui.IzTheme
import com.dvlvnt.iz.ui.MapScreen
import com.dvlvnt.iz.ui.ShareHome
import com.dvlvnt.iz.ui.ShareJoin
import com.dvlvnt.iz.ui.Welcome
import org.osmdroid.config.Configuration
import java.io.File

class IzApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifs.channels(this)
        Configuration.getInstance().apply {
            load(this@IzApp, getSharedPreferences("osm", MODE_PRIVATE))
            userAgentValue = "Iz/1.0 (com.dvlvnt.iz)"
            osmdroidBasePath = File(cacheDir, "osm")
            osmdroidTileCache = File(cacheDir, "osm/tiles")
            tileFileSystemCacheMaxBytes = 300L * 1024 * 1024
            tileFileSystemCacheTrimBytes = 240L * 1024 * 1024
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(C.Bg.toArgb(), C.Bg.toArgb()),
            navigationBarStyle = SystemBarStyle.light(0x00000000, 0x00000000),
        )
        setContent { IzTheme { App() } }
    }

    override fun onStart() {
        super.onStart()
        when (Store.role) {
            "admin" -> if (Store.code != null) WatchService.start(this)
            "share" -> if (Store.paired) ShareService.start(this)
        }
    }
}

private fun initial(): String = when (Store.role) {
    "admin" -> if (Store.paired) "map" else "pair"
    "share" -> if (Store.paired) "share" else "join"
    else -> "welcome"
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    var screen by remember { mutableStateOf(initial()) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun startAdmin() {
        Store.role = "admin"
        if (Store.code == null) Store.code = Crypto.newCode()
        WatchService.start(ctx)
        if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
        screen = "pair"
    }

    fun backToStart() {
        WatchService.stop(ctx); ShareService.stop(ctx)
        Store.reset()
        Live.loc.value = null; Live.trail.value = emptyList(); Live.bye.value = false; Live.sos.value = null
        Live.address.value = null; Live.pausedUntil.value = 0L
        screen = "welcome"
    }

    LaunchedEffect(Unit) {
        if (Store.role == "admin" && Store.code != null) WatchService.start(ctx)
    }

    BackHandler(enabled = screen == "pair" && !Store.paired || screen == "join") { backToStart() }

    AnimatedContent(screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { s ->
        when (s) {
            "welcome" -> Welcome { role ->
                if (role == "admin") startAdmin() else { Store.role = "share"; screen = "join" }
            }
            "pair" -> AdminPair(
                onPaired = { screen = "map" },
                onBack = { if (Store.paired) screen = "map" else backToStart() },
            )
            "map" -> MapScreen(
                onUnpaired = {
                    Store.reset()
                    screen = "welcome"
                },
                onNewCode = {
                    // diğer telefon paylaşımı bitirdi: yeni kodla baştan
                    Store.reset()
                    Live.loc.value = null; Live.trail.value = emptyList(); Live.bye.value = false
                    Live.address.value = null; Live.pausedUntil.value = 0L
                    startAdmin()
                },
                onShowCode = { screen = "pair" },
            )
            "join" -> ShareJoin(
                onDone = { ShareService.start(ctx); screen = "share" },
                onBack = { backToStart() },
            )
            "share" -> ShareHome(onEnded = { screen = "welcome" })
        }
    }
}
