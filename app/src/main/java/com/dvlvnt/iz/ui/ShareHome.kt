package com.dvlvnt.iz.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dvlvnt.iz.data.Store
import com.dvlvnt.iz.data.Tr
import com.dvlvnt.iz.svc.Cmd
import com.dvlvnt.iz.svc.Live
import com.dvlvnt.iz.svc.ShareService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun bgGranted(c: Context) = Build.VERSION.SDK_INT < 29 ||
    ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun batteryFree(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareHome(onEnded: () -> Unit) {
    val ctx = LocalContext.current
    val conn by Live.conn.collectAsState()
    val watchedAt by Live.watchedAt.collectAsState()
    val lastSent by Live.lastSent.collectAsState()
    val paused by Live.myPaused.collectAsState()
    val pokedAt by Live.pokedAt.collectAsState()
    val sosAt by Live.sosSentAt.collectAsState()
    val seenAt by Live.sosSeenAt.collectAsState()
    val ended by Live.ended.collectAsState()
    val gps by Live.gpsOk.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    LaunchedEffect(ended) { if (ended) { Live.ended.value = false; onEnded() } }

    // izin/pil durumu ekrana dönünce yenilensin
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { tick++; ShareService.start(ctx) } }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val bgOk = remember(tick) { bgGranted(ctx) }
    val batOk = remember(tick) { batteryFree(ctx) }
    val locOk = remember(tick) { ShareService.hasLoc(ctx) }

    val bgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val stepsOk = remember(tick) {
        Build.VERSION.SDK_INT < 29 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    }
    val stepsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++; ShareService.start(ctx) }

    val isPaused = paused > now
    val watched = now - watchedAt < 80_000
    val peer = Store.peerName.ifBlank { "Diğer telefon" }
    var sheet by remember { mutableIntStateOf(0) } // 1 mola, 2 menü
    var confirmEnd by remember { mutableStateOf(false) }

    Screen {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                when {
                    isPaused -> Pill("Molada", C.SunL, C.SunD, dot = C.Sun)
                    conn == 0 -> Pill("Bağlanıyor", C.Card, C.Soft, dot = C.Sun)
                    !locOk || !gps -> Pill("Konum kapalı", C.TomatoL, C.TomatoD, dot = C.Tomato)
                    else -> Pill("Paylaşılıyor", C.MintL, C.MintD, dot = C.Mint)
                }
                Spacer(Modifier.weight(1f))
                RoundSticker(Icons.Rounded.MoreHoriz, "Menü", { sheet = 2 }, size = 46.dp)
            }

            Box(Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                Bean(bean(Store.color), 190.dp, mood = when {
                    isPaused -> BeanArt.SLEEPY
                    sosAt > 0 && now - sosAt < 15 * 60_000L && seenAt == 0L -> BeanArt.ALARM
                    watched -> BeanArt.LOOK
                    else -> BeanArt.HAPPY
                })
                if (isPaused) Zzz(Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 18.dp))
                androidx.compose.animation.AnimatedVisibility(
                    visible = watched && !isPaused, modifier = Modifier.align(Alignment.TopStart),
                    enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut(),
                ) {
                    Row(
                        Modifier.sticker(radius = 18.dp, lift = 3.dp, color = C.Card).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Visibility, null, tint = C.Gum, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("$peer bakıyor", style = T.tiny.copy(color = C.Ink))
                    }
                }
            }

            Text(
                if (isPaused) "Moladasın" else "Konumun $peer ile paylaşılıyor",
                style = T.h1, textAlign = TextAlign.Center,
            )
            Gap(6.dp)
            Text(
                when {
                    isPaused -> if (paused == Long.MAX_VALUE) "Sen devam ettirene kadar konumun gizli" else "${Tr.clock(paused)} saatine kadar konumun gizli"
                    !locOk -> "Konum izni kapalı. Ayarlardan izin ver."
                    lastSent > 0 -> "Son gönderim ${Tr.ago(lastSent, now)}"
                    else -> "İlk konum hazırlanıyor"
                },
                style = T.body.copy(color = C.Soft), textAlign = TextAlign.Center,
            )

            // dürtme
            AnimatedVisibility(pokedAt > 0 && now - pokedAt < 30 * 60_000L) {
                Row(
                    Modifier.padding(top = 18.dp).fillMaxWidth().sticker(C.GumL).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("$peer seni dürttü", style = T.h3)
                        Text("Her şey yolunda mı?", style = T.small)
                    }
                    Candy("İyiyim", { Live.outbox.tryEmit(Cmd.Fine) }, icon = Icons.Rounded.Favorite, height = 46.dp)
                }
            }

            Gap(22.dp)
            HelpButton(sent = sosAt > 0 && now - sosAt < 15 * 60_000L, seen = seenAt > sosAt && sosAt > 0, peer = peer) {
                Live.outbox.tryEmit(Cmd.Sos)
            }
            Gap(22.dp)

            if (isPaused) {
                Candy("Devam et", { Live.outbox.tryEmit(Cmd.Resume) }, Modifier.fillMaxWidth(), color = C.Mint, dark = C.MintD, icon = Icons.Rounded.PlayArrow)
            } else {
                Candy("Mola ver", { sheet = 1 }, Modifier.fillMaxWidth(), color = C.Sun, dark = C.SunD, textColor = C.Ink, icon = Icons.Rounded.Pause)
            }

            // ipuçları
            if (!locOk) {
                Gap(16.dp)
                Tip(Icons.Rounded.LocationOff, "Konum izni gerekli", "Ayarlardan İz'e konum izni ver", "Ayarları aç") {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }
            } else if (!bgOk) {
                Gap(16.dp)
                Tip(
                    Icons.Rounded.RestartAlt, "Telefon yeniden başlayınca da sürsün",
                    "Konum iznini “Her zaman izin ver” yaparsan paylaşım kendiliğinden devam eder", "İzin ver",
                ) {
                    if (Build.VERSION.SDK_INT >= 29) bgLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
            }
            if (locOk && !stepsOk) {
                Gap(12.dp)
                Tip(
                    Icons.AutoMirrored.Rounded.DirectionsWalk, "Adımları say",
                    "GPS titremesini yürüyüş sanmaz, gerçek adımları anında gösterir", "İzin ver",
                ) {
                    if (Build.VERSION.SDK_INT >= 29) stepsLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                }
            }
            if (!batOk) {
                Gap(12.dp)
                Tip(
                    Icons.Rounded.BatterySaver, "Pil tasarrufu durdurmasın",
                    "Bazı telefonlar arka plandaki uygulamaları uyutur. İz'i serbest bırak.", "Serbest bırak",
                ) { askBattery(ctx) }
            }
            Gap(24.dp)
        }
    }

    if (sheet == 1) {
        ModalBottomSheet(onDismissRequest = { sheet = 0 }, containerColor = C.Card) {
            Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 30.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bean(bean(Store.color), 56.dp, mood = BeanArt.SLEEPY)
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text("Ne kadar mola?", style = T.h2)
                        Text("$peer molada olduğunu görür, nerede olduğunu görmez.", style = T.small)
                    }
                }
                Gap(14.dp)
                listOf("30 dakika" to 30 * 60_000L, "1 saat" to 3600_000L, "3 saat" to 3 * 3600_000L, "Ben açana kadar" to -1L).forEach { (t, ms) ->
                    MenuRow(t, if (ms > 0) "${Tr.clock(System.currentTimeMillis() + ms)} saatinde kendiliğinden açılır" else "Devam et diyene kadar") {
                        sheet = 0
                        Live.outbox.tryEmit(Cmd.Pause(if (ms > 0) System.currentTimeMillis() + ms else Long.MAX_VALUE))
                    }
                }
            }
        }
    }
    if (sheet == 2) {
        ModalBottomSheet(onDismissRequest = { sheet = 0 }, containerColor = C.Card) {
            Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 30.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bean(bean(Store.peerColor), 56.dp, mood = BeanArt.LOOK)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(peer, style = T.h3)
                        Text("Seni takip ediyor", style = T.small)
                    }
                }
                Gap(16.dp)
                MenuRow("Paylaşımı bitir", "Eşleşme silinir, $peer artık seni göremez", danger = true) { confirmEnd = true }
            }
        }
    }
    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            containerColor = C.Card,
            title = { Text("Paylaşım bitsin mi?", style = T.h2) },
            text = { Text("Diğer telefona haber veririm. Yeniden paylaşmak için yeni bir kod gerekir.", style = T.body) },
            confirmButton = {
                TextButton(onClick = { confirmEnd = false; sheet = 0; Live.outbox.tryEmit(Cmd.StopShare) }) {
                    Text("Bitir", style = T.bodyB.copy(color = C.TomatoD))
                }
            },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Vazgeç", style = T.bodyB.copy(color = C.Ink)) } },
        )
    }
}

@SuppressLint("BatteryLife")
private fun askBattery(c: Context) {
    runCatching {
        c.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}")))
    }.onFailure { runCatching { c.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
}

/** Basılı tutunca dolan yardım düğmesi; yanlışlıkla basılmasın diye. */
@Composable
private fun HelpButton(sent: Boolean, seen: Boolean, peer: String, onFire: () -> Unit) {
    val prog = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(132.dp)
                .semantics { contentDescription = "Yardım iste, basılı tut" }
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        val j = scope.launch {
                            prog.animateTo(1f, tween(1500, easing = LinearEasing))
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onFire()
                        }
                        tryAwaitRelease()
                        if (prog.value < 1f) {
                            j.cancel()
                            scope.launch { prog.animateTo(0f, tween(250)) }
                        } else scope.launch { delay(700); prog.snapTo(0f) }
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            val v = prog.value
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                drawCircle(C.TomatoL, r)
                drawCircle(C.TomatoD, r * 0.78f, center = Offset(center.x, center.y + 5.dp.toPx()))
                drawCircle(C.Tomato, r * 0.78f, center = Offset(center.x, center.y + v * 4.dp.toPx()))
                if (v > 0f) {
                    val s = 7.dp.toPx()
                    drawArc(
                        C.TomatoD, -90f, 360f * v, false,
                        topLeft = Offset(s / 2, s / 2), size = Size(size.width - s, size.height - s),
                        style = Stroke(s, cap = StrokeCap.Round),
                    )
                }
            }
            Text("Yardım", style = T.h2.copy(color = Color.White))
        }
        Gap(8.dp)
        Text(
            when {
                seen -> "$peer çağrını gördü"
                sent -> "Çağrın gitti, konumun sık gönderiliyor"
                else -> "Acil durumda basılı tut"
            },
            style = T.small.copy(color = if (seen) C.MintD else if (sent) C.TomatoD else C.Soft),
        )
    }
}

@Composable
private fun Tip(icon: ImageVector, title: String, text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.Card).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(C.Bg2), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = C.Grape, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = T.bodyB)
            Text(text, style = T.small)
            TextButton(onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text(action, style = T.bodyB.copy(color = C.Grape))
            }
        }
    }
}
