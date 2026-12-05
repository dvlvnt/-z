package com.dvlvnt.iz.ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dvlvnt.iz.data.Loc
import com.dvlvnt.iz.data.Store
import com.dvlvnt.iz.data.Tr
import com.dvlvnt.iz.data.Zone
import com.dvlvnt.iz.svc.Cmd
import com.dvlvnt.iz.svc.Live
import kotlinx.coroutines.delay
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import java.util.UUID

private data class Mood(val title: String, val color: Color, val light: Color, val bean: Int)

private fun moodOf(l: Loc?, paused: Long, stillSince: Long, sos: Boolean, bye: Boolean, now: Long): Mood = when {
    bye -> Mood("Paylaşım kapalı", C.Soft, C.Bg2, BeanArt.SLEEPY)
    sos -> Mood("Yardım istiyor!", C.Tomato, C.TomatoL, BeanArt.ALARM)
    paused > now -> Mood("Mola veriyor", C.SunD, C.SunL, BeanArt.SLEEPY)
    l == null -> Mood("Konum bekleniyor", C.Soft, C.Bg2, BeanArt.LOOK)
    now - l.ts > 15 * 60_000L -> Mood("Sinyal yok", C.Soft, C.Bg2, BeanArt.SLEEPY)
    l.spd >= 6.5f -> Mood("Araçta", C.Grape, Color(0xFFEDE6FF), BeanArt.HAPPY)
    l.spd >= 2.6f -> Mood("Koşuyor", C.GumD, C.GumL, BeanArt.HAPPY)
    l.hasSteps -> if (now - l.sa < 45_000 && now - l.ts < 3 * 60_000L) Mood("Yürüyor", C.MintD, C.MintL, BeanArt.HAPPY)
        else Mood("Duruyor", C.MintD, C.MintL, BeanArt.HAPPY)
    l.spd >= 0.7f && now - stillSince < 3 * 60_000L -> Mood("Yürüyor", C.MintD, C.MintL, BeanArt.HAPPY)
    else -> Mood("Duruyor", C.MintD, C.MintL, BeanArt.HAPPY)
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("ClickableViewAccessibility")
@Composable
fun MapScreen(onUnpaired: () -> Unit, onNewCode: () -> Unit, onShowCode: () -> Unit) {
    val ctx = LocalContext.current
    val density = ctx.resources.displayMetrics.density
    val loc by Live.loc.collectAsState()
    val trail by Live.trail.collectAsState()
    val zones by Live.zones.collectAsState()
    val paused by Live.pausedUntil.collectAsState()
    val still by Live.stillSince.collectAsState()
    val sos by Live.sos.collectAsState()
    val bye by Live.bye.collectAsState()
    val addr by Live.address.collectAsState()
    val conn by Live.conn.collectAsState()
    val fineAt by Live.fineAt.collectAsState()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }

    var follow by remember { mutableStateOf(true) }
    var showTrail by remember { mutableStateOf(Store.trailOn) }
    var addAt by remember { mutableStateOf<GeoPoint?>(null) }
    var sheet by remember { mutableStateOf(0) } // 1 yerler, 2 menü
    var poked by remember { mutableLongStateOf(0L) }

    val beanOv = remember { BeanOverlay(density) }
    val trailOv = remember { TrailOverlay(density) }
    val zoneOv = remember { ZoneOverlay(density) }
    var mapRef by remember { mutableStateOf<MapView?>(null) }

    val mood = moodOf(loc, paused, still, sos != null, bye, now)

    // ekranda olduğumuzu diğer telefona bildir + yolu iste
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> {
                    Live.watching.value = true
                    Live.outbox.tryEmit(Cmd.History)
                    mapRef?.onResume()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    Live.watching.value = false
                    mapRef?.onPause()
                }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); Live.watching.value = false }
    }

    // canlı çizim döngüsü
    LaunchedEffect(mapRef) {
        val m = mapRef ?: return@LaunchedEffect
        var f = 0
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            if (++f % 2 == 0) m.invalidate()
        }
    }

    // konum geldikçe fasulyeyi kaydır
    var lastTs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(loc, mapRef) {
        val m = mapRef ?: return@LaunchedEffect
        val l = loc ?: return@LaunchedEffect
        val glide = if (lastTs == 0L) 0L else ((l.ts - lastTs) * 0.85).toLong()
        val first = beanOv.position() == null
        val cur = beanOv.position()
        val jitter = cur != null && l.hasSteps && !l.walking && l.spd < 2.6f &&
            com.dvlvnt.iz.data.Geo.m(cur.latitude, cur.longitude, l.lat, l.lng) < maxOf(l.acc.toDouble(), 30.0)
        if (!jitter) beanOv.setTarget(l.lat, l.lng, glide)
        lastTs = l.ts
        if (first) {
            m.controller.setZoom(16.5)
            m.controller.setCenter(GeoPoint(l.lat, l.lng))
        } else if (follow) m.controller.animateTo(GeoPoint(l.lat, l.lng), m.zoomLevelDouble, 900L)
    }
    LaunchedEffect(sos) {
        val s = sos ?: return@LaunchedEffect
        follow = true
        if (s.lat != 0.0) mapRef?.controller?.animateTo(GeoPoint(s.lat, s.lng), 17.0, 800L)
    }

    beanOv.color = bean(Store.peerColor).toArgb()
    beanOv.name = Store.peerName
    beanOv.mood = mood.bean
    beanOv.acc = loc?.acc ?: 0f
    beanOv.live = loc != null && now - (loc?.ts ?: 0) < 5 * 60_000L && !bye
    beanOv.bearing = loc?.let { if (it.spd > 1.2f && it.brg != 0f) it.brg else Float.NaN } ?: Float.NaN
    trailOv.pts = trail
    trailOv.show = showTrail
    zoneOv.zones = zones

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        AndroidView(
            factory = { c ->
                MapView(c).apply {
                    setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK)
                    // OSM karolarını biraz yumuşat: daha az doygun, hafif leylak
                    overlayManager.tilesOverlay.setColorFilter(
                        android.graphics.ColorMatrixColorFilter(
                            android.graphics.ColorMatrix().apply {
                                setSaturation(0.72f)
                                postConcat(android.graphics.ColorMatrix(floatArrayOf(
                                    0.96f, 0f, 0f, 0f, 10f,
                                    0f, 0.94f, 0f, 0f, 8f,
                                    0f, 0f, 0.96f, 0f, 16f,
                                    0f, 0f, 0f, 1f, 0f,
                                )))
                            },
                        ),
                    )
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    isTilesScaledToDpi = true
                    isHorizontalMapRepetitionEnabled = false
                    isVerticalMapRepetitionEnabled = false
                    setScrollableAreaLimitLatitude(MapView.getTileSystem().maxLatitude, MapView.getTileSystem().minLatitude, 0)
                    minZoomLevel = 3.0
                    overlayManager.tilesOverlay.loadingBackgroundColor = C.Bg.toArgb()
                    overlayManager.tilesOverlay.loadingLineColor = C.Bg2.toArgb()
                    controller.setZoom(5.0)
                    controller.setCenter(GeoPoint(45.0, 18.0))
                    overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?) = false
                        override fun longPressHelper(p: GeoPoint?): Boolean { addAt = p; return true }
                    }))
                    overlays.add(zoneOv)
                    overlays.add(trailOv)
                    overlays.add(beanOv)
                    setOnTouchListener { _, e ->
                        if (e.actionMasked == MotionEvent.ACTION_MOVE) follow = false
                        false
                    }
                    mapRef = this
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.onDetach() },
        )

        // üst çubuk
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.sticker(radius = 26.dp, lift = 4.dp).padding(start = 4.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Bean(bean(Store.peerColor), 44.dp, mood = mood.bean)
                Column {
                    Text(Store.peerName.ifBlank { "Diğer telefon" }, style = T.h3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val live = loc != null && now - (loc?.ts ?: 0) < 90_000 && paused <= now && !bye
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (conn == 0) C.Sun else if (live) C.Mint else C.Line))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            when {
                                conn == 0 -> "Bağlanıyor"
                                live -> "Canlı"
                                loc != null -> Tr.ago(loc!!.ts, now)
                                else -> "Bekleniyor"
                            },
                            style = T.tiny,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            RoundSticker(Icons.Rounded.MoreHoriz, "Menü", { sheet = 2 })
        }

        Text(
            "© OpenStreetMap katkıcıları",
            style = T.tiny.copy(color = C.Ink.copy(alpha = 0.6f)),
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 72.dp, end = 14.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.75f)).padding(horizontal = 6.dp, vertical = 2.dp),
        )

        // sağdaki düğmeler
        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RoundSticker(Icons.Rounded.GpsFixed, "Takip et", {
                follow = true
                loc?.let { mapRef?.controller?.animateTo(GeoPoint(it.lat, it.lng), maxOf(mapRef?.zoomLevelDouble ?: 16.0, 16.0), 700L) }
            }, active = follow)
            RoundSticker(Icons.Rounded.ZoomOutMap, "Bugünkü yolu sığdır", {
                val pts = trail.map { GeoPoint(it.lat, it.lng) } + listOfNotNull(loc?.let { GeoPoint(it.lat, it.lng) })
                if (pts.size >= 2) {
                    follow = false
                    mapRef?.zoomToBoundingBox(BoundingBox.fromGeoPoints(pts).increaseByScale(1.4f), true, (60 * density).toInt())
                }
            })
            RoundSticker(Icons.Rounded.Timeline, "Yolu göster", {
                showTrail = !showTrail; Store.trailOn = showTrail
            }, active = showTrail)
        }

        // yardım çağrısı
        AnimatedVisibility(
            sos != null,
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 76.dp, start = 14.dp, end = 14.dp),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
        ) {
            val pulse by rememberInfiniteTransition(label = "p").animateFloat(
                0.85f, 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "a",
            )
            Row(
                Modifier.fillMaxWidth().sticker(C.Tomato.copy(alpha = pulse)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${Store.peerName} yardım istiyor!", style = T.h3.copy(color = Color.White))
                    sos?.let { Text("${Tr.clock(it.ts)} · pil %${it.bat}", style = T.small.copy(color = Color.White.copy(alpha = 0.85f))) }
                }
                Candy("Gördüm", { Live.outbox.tryEmit(Cmd.SeenSos) }, color = Color.White, dark = C.TomatoD, textColor = C.TomatoD, height = 46.dp)
            }
        }

        // alt kart
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(14.dp)
                .sticker(radius = 30.dp).padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(mood.title, style = T.h1.copy(color = mood.color))
                    val sub = when {
                        bye -> "Paylaşımı kapattı. Yeni bir kodla yeniden eşleşebilirsin."
                        paused > now -> if (paused == Long.MAX_VALUE) "Konumunu bir süreliğine gizledi" else "${Tr.clock(paused)} saatine kadar konumunu gizledi"
                        loc == null -> "Diğer telefon ilk konumu gönderince burada görünecek"
                        else -> addr ?: "Adres bulunuyor…"
                    }
                    Text(sub, style = T.body.copy(color = C.Soft), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val l = loc
                if (l != null && paused <= now && !bye && l.spd >= 0.7f && (!l.hasSteps || l.walking || l.spd >= 2.6f)) {
                    Spacer(Modifier.width(10.dp))
                    Column(
                        Modifier.clip(RoundedCornerShape(18.dp)).background(mood.light).padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("${(l.spd * 3.6f).toInt()}", style = T.h2.copy(color = mood.color))
                        Text("km/sa", style = T.tiny.copy(color = mood.color))
                    }
                }
            }
            val l = loc
            if (l != null && !bye) {
                Gap(12.dp)
                Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (l.bat >= 0) {
                        val low = l.bat <= 15 && !l.chg
                        Pill(
                            "%${l.bat}", if (low) C.TomatoL else C.Bg, if (low) C.TomatoD else C.Ink,
                            icon = when { l.chg -> Icons.Rounded.BatteryChargingFull; low -> Icons.Rounded.BatteryAlert; else -> Icons.Rounded.BatteryFull },
                        )
                    }
                    Pill(Tr.ago(l.ts, now), C.Bg, C.Ink, icon = Icons.Rounded.Schedule)
                    if (l.hasSteps) Pill("%,d adım".format(l.stp).replace(',', '.'), C.Bg, C.Ink, icon = Icons.AutoMirrored.Rounded.DirectionsWalk)
                    if (paused <= now && (mood.title == "Duruyor") && still > 0) Pill(Tr.dur(now - still), C.Bg, C.Ink, icon = Icons.Rounded.LocationOn)
                    else if (l.acc > 0 && !l.hasSteps) Pill("±${l.acc.toInt()} m", C.Bg, C.Ink, icon = Icons.Rounded.GpsFixed)
                }
            }
            Gap(14.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (bye) {
                    Candy("Yeni kod", onNewCode, Modifier.weight(1f))
                } else {
                    val recent = now - poked < 60_000 && fineAt < poked
                    Candy(
                        when {
                            fineAt > poked && now - fineAt < 120_000 -> "İyiymiş!"
                            recent -> "Dürttün"
                            else -> "Dürt"
                        },
                        { poked = System.currentTimeMillis(); Live.outbox.tryEmit(Cmd.Poke) },
                        Modifier.weight(1f), icon = Icons.Rounded.Favorite, enabled = !recent,
                    )
                    Candy(
                        "Yerler", { sheet = 1 }, Modifier.weight(1f),
                        color = C.Mint, dark = C.MintD, icon = Icons.Rounded.Place,
                    )
                }
            }
        }
    }

    // yer ekleme
    addAt?.let { p ->
        AddZone(p, onDone = { z ->
            if (z != null) {
                val list = Live.zones.value + z
                Live.zones.value = list; Store.zones = list
            }
            addAt = null
        })
    }

    if (sheet == 1) {
        ModalBottomSheet(onDismissRequest = { sheet = 0 }, containerColor = C.Card) {
            Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 30.dp)) {
                Text("Yerler", style = T.h2)
                Gap(4.dp)
                Text("${Store.peerName} bir yere varınca ya da oradan ayrılınca haber veririm.", style = T.small)
                Gap(14.dp)
                if (zones.isEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.MintL).padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = C.MintD)
                        Spacer(Modifier.width(10.dp))
                        Text("Haritada bir yere basılı tut, oraya bir ad ver: Ev, Okul, İş…", style = T.bodyB.copy(color = C.MintD))
                    }
                }
                zones.forEach { z ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(C.Bg)
                            .clickable {
                                sheet = 0; follow = false
                                mapRef?.controller?.animateTo(GeoPoint(z.lat, z.lng), 16.5, 700L)
                            }
                            .padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Place, null, tint = C.MintD)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(z.name, style = T.bodyB)
                            Text("${z.r} m çevresi", style = T.tiny)
                        }
                        IconButton(onClick = {
                            val list = Live.zones.value.filter { it.id != z.id }
                            Live.zones.value = list; Store.zones = list
                        }) { Icon(Icons.Rounded.Delete, "Sil", tint = C.Soft) }
                    }
                }
            }
        }
    }

    var confirm by remember { mutableStateOf(false) }
    if (sheet == 2) {
        ModalBottomSheet(onDismissRequest = { sheet = 0 }, containerColor = C.Card) {
            Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 30.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bean(bean(Store.color), 56.dp)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(Store.name, style = T.h3)
                        Text("Bu telefon takip ediyor", style = T.small)
                    }
                }
                Gap(16.dp)
                MenuRow("Eşleşme kodunu göster", "Diğer telefonu yeniden kurduysan bu kodu gir") { sheet = 0; onShowCode() }
                MenuRow("Takibi bitir", "Eşleşme silinir, diğer telefon paylaşmayı bırakır", danger = true) { confirm = true }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = C.Card,
            title = { Text("Takip bitsin mi?", style = T.h2) },
            text = { Text("${Store.peerName} konumunu artık paylaşmaz. Yeniden eşleşmek için yeni kod gerekir.", style = T.body) },
            confirmButton = {
                TextButton(onClick = { confirm = false; sheet = 0; Live.outbox.tryEmit(Cmd.Unpair); onUnpaired() }) {
                    Text("Bitir", style = T.bodyB.copy(color = C.TomatoD))
                }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Vazgeç", style = T.bodyB.copy(color = C.Ink)) } },
        )
    }
}

@Composable
fun MenuRow(title: String, sub: String, danger: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp))
            .background(if (danger) C.TomatoL else C.Bg).clickable(onClick = onClick).padding(16.dp),
    ) {
        Text(title, style = T.bodyB.copy(color = if (danger) C.TomatoD else C.Ink))
        Text(sub, style = T.small)
    }
}

@Composable
private fun AddZone(p: GeoPoint, onDone: (Zone?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var r by remember { mutableStateOf(200f) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        containerColor = C.Card,
        title = { Text("Yeni yer", style = T.h2) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Ev", "Okul", "İş", "Spor").forEach { s ->
                        val sel = name == s
                        Text(
                            s, style = T.bodyB.copy(color = if (sel) Color.White else C.MintD),
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) C.Mint else C.MintL)
                                .clickable { name = s }.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
                Gap(12.dp)
                androidx.compose.material3.OutlinedTextField(
                    name, { if (it.length <= 18) name = it }, singleLine = true,
                    placeholder = { Text("ya da kendin yaz", style = T.body.copy(color = C.Soft)) },
                    shape = RoundedCornerShape(16.dp), textStyle = T.bodyB,
                    modifier = Modifier.fillMaxWidth(),
                )
                Gap(16.dp)
                Text("Çevresi: ${r.toInt()} m", style = T.bodyB)
                Slider(
                    r, { r = (it / 50f).toInt() * 50f }, valueRange = 100f..1000f,
                    colors = SliderDefaults.colors(thumbColor = C.Mint, activeTrackColor = C.Mint, inactiveTrackColor = C.MintL),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onDone(Zone(UUID.randomUUID().toString().take(8), name.trim(), p.latitude, p.longitude, r.toInt())) },
            ) { Text("Kaydet", style = T.bodyB.copy(color = if (name.isNotBlank()) C.MintD else C.Line)) }
        },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Vazgeç", style = T.bodyB.copy(color = C.Ink)) } },
    )
}
