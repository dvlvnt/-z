package com.dvlvnt.iz.svc

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.net.ConnectivityManager
import android.net.Network
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dvlvnt.iz.data.Chan
import com.dvlvnt.iz.data.Geo
import com.dvlvnt.iz.data.Loc
import com.dvlvnt.iz.data.Pt
import com.dvlvnt.iz.data.Store
import com.dvlvnt.iz.data.Tr
import com.dvlvnt.iz.net.Relay
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** Paylaşan telefon: konumu şifreleyip gönderir. Kullanıcı her an duraklatabilir. */
class ShareService : Service() {
    companion object {
        const val PAUSE1H = "pause1h"
        const val RESUME = "resume"
        const val FINE = "fine"
        @Volatile var running = false

        fun hasLoc(c: Context) =
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        fun start(c: Context) = runCatching {
            if (hasLoc(c) && Store.paired) ContextCompat.startForegroundService(c, Intent(c, ShareService::class.java))
        }
        fun stop(c: Context) { c.stopService(Intent(c, ShareService::class.java)) }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ch: Chan? = null
    private var relay: Relay? = null
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var curIv = 0L
    private var last: Loc? = null
    private var anchor: Location? = null
    private var lastMoveAt = 0L
    private var moving = false
    private var lastPub = 0L
    private var lastStored: Pt? = null
    private var sosUntil = 0L
    private var netCb: ConnectivityManager.NetworkCallback? = null

    // ---- adım sayar ----
    private var stepsOn = false
    private var stepsToday = -1
    private var lastStepAt = 0L

    private val stepL = object : SensorEventListener {
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        override fun onSensorChanged(e: SensorEvent) {
            when (e.sensor.type) {
                Sensor.TYPE_STEP_DETECTOR -> onStep()
                Sensor.TYPE_STEP_COUNTER -> onCount(e.values[0].toLong())
            }
        }
    }

    private fun canSteps() = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    private fun setupSteps() {
        if (stepsOn || !canSteps()) return
        val sm = getSystemService(SensorManager::class.java) ?: return
        val counter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val detector = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        if (counter == null && detector == null) return
        counter?.let { sm.registerListener(stepL, it, SensorManager.SENSOR_DELAY_NORMAL, 0) }
        detector?.let { sm.registerListener(stepL, it, SensorManager.SENSOR_DELAY_NORMAL, 0) }
        stepsOn = true
        if (stepsToday < 0) stepsToday = if (Store.long("sday") == Tr.startOfDay()) Store.long("sacc").toInt() else 0
    }

    /** Sayaç telefon açıldığından beri toplamı verir; günlüğe çeviriyoruz. */
    private fun onCount(v: Long) {
        val day = Tr.startOfDay()
        var base = Store.long("sbase"); var acc = Store.long("sacc"); val lastV = Store.long("slast")
        if (Store.long("sday") != day) { Store.long("sday", day); base = v; acc = 0 }
        else if (v < lastV) { acc += lastV - base; base = v } // telefon yeniden başlamış
        if (base == 0L && acc == 0L && lastV == 0L) base = v
        Store.long("sbase", base); Store.long("slast", v)
        val today = (acc + v - base).coerceAtLeast(0)
        Store.long("sacc", acc)
        val before = stepsToday
        stepsToday = today.toInt()
        if (before in 0 until stepsToday) onStep()
    }

    private fun onStep() {
        val t = now()
        val idle = t - lastStepAt > 60_000
        lastStepAt = t
        if (!moving) { moving = true; lastMoveAt = t; reRequest() }
        if (idle && !isPaused()) fixNow()
    }

    private val cb = object : LocationCallback() {
        override fun onLocationResult(r: LocationResult) { r.lastLocation?.let { onFix(it) } }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifs.channels(this)
        running = true
        Live.myPaused.value = Store.pauseUntil.takeIf { it > now() } ?: 0L
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, Notifs.FG, notif(), type)
        } catch (_: Exception) {
            running = false; stopSelf(); return
        }
        val code = Store.code
        if (code == null || !Store.paired) { stopSelf(); return }
        Live.ended.value = false
        scope.launch {
            val c = withContext(Dispatchers.Default) { Chan(code) }
            ch = c
            val r = Relay("iz-" + Store.install + "-s", clean = false, onMsg = { t, b -> scope.launch { handle(t, b) } }, onUp = { Live.conn.value = it })
            relay = r
            listOf("c", "a", "i").forEach { r.subscribe(c.t(it)) }
            r.start()
            r.publish(c.t("p"), c.seal(JSONObject().put("t", "hi").put("name", Store.name).put("color", Store.color).put("ts", now())), retain = true, key = "p")
            if (isPaused()) pubPause()
            watchNet()
            setupSteps()
            reRequest()
            ticker()
            outbox()
        }
        withContext0 { Store.pruneTrail() }
    }

    private fun withContext0(f: () -> Unit) = scope.launch(Dispatchers.IO) { f() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        setupSteps()
        when (intent?.action) {
            PAUSE1H -> pause(now() + 3600_000L)
            RESUME -> resume()
            FINE -> fine()
        }
        return START_STICKY
    }

    private fun now() = System.currentTimeMillis()
    private fun isPaused() = Store.pauseUntil > now()
    private fun watched() = now() - Live.watchedAt.value < 80_000

    private fun want(): Long = when {
        now() < sosUntil || watched() -> 3_000L
        moving -> 20_000L
        else -> 90_000L
    }

    @SuppressLint("MissingPermission")
    private fun reRequest(force: Boolean = false) {
        if (isPaused()) {
            if (curIv != -1L) { fused.removeLocationUpdates(cb); curIv = -1L }
            return
        }
        val iv = want()
        if (iv == curIv && !force) return
        curIv = iv
        fused.removeLocationUpdates(cb)
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, iv)
            .setMinUpdateIntervalMillis(minOf(iv, 2_000L))
            .setWaitForAccurateLocation(false)
            .build()
        try {
            fused.requestLocationUpdates(req, cb, Looper.getMainLooper())
            Live.gpsOk.value = true
        } catch (_: SecurityException) {
            Live.gpsOk.value = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun fixNow() {
        if (isPaused()) return
        runCatching {
            fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).addOnSuccessListener { l -> if (l != null) onFix(l, true) }
        }
    }

    private fun battery(): Pair<Int, Boolean> {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1 to false
        val lv = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val pct = if (lv >= 0 && sc > 0) lv * 100 / sc else -1
        return pct to (st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL)
    }

    private fun onFix(l: Location, force: Boolean = false) {
        if (isPaused()) return
        val t = now()
        val a = anchor
        val spd = if (l.hasSpeed()) l.speed else 0f
        if (a == null) { anchor = l; lastMoveAt = 0L }
        else if (stepsOn) {
            // adım sayar varsa GPS titremesine kanma: adım, araç hızı ya da büyük yer değişimi
            if (t - lastStepAt < 45_000 || (spd > 2.6f && l.accuracy < 50) || a.distanceTo(l) > 150) { anchor = l; lastMoveAt = t }
        } else if (a.distanceTo(l) > 60 || (spd > 1.2f && l.accuracy < 50)) {
            anchor = l; lastMoveAt = t
        }
        val wasMoving = moving
        moving = t - lastMoveAt < (if (stepsOn) 90_000L else 4 * 60_000L)

        val (bat, chg) = battery()
        val loc = Loc(
            l.latitude, l.longitude, l.accuracy, if (l.hasSpeed()) l.speed else 0f,
            if (l.hasBearing()) l.bearing else 0f, bat, chg, t, watched() || t < sosUntil,
            if (stepsOn) stepsToday else -1, lastStepAt,
        )
        last = loc

        val ls = lastStored
        if (l.accuracy < 80 && moving && (ls == null || Geo.m(ls.lat, ls.lng, loc.lat, loc.lng) > 12 || t - ls.ts > 10 * 60_000L)) {
            val p = Pt(t, loc.lat, loc.lng)
            lastStored = p
            scope.launch(Dispatchers.IO) { Store.addPt(p) }
        }

        if (force || t - lastPub >= want() - 1_500) publish(loc)
        if (wasMoving != moving) reRequest()
    }

    private fun publish(loc: Loc) {
        val c = ch ?: return
        relay?.publish(c.t("l"), c.seal(loc.json()), retain = true, key = "l")
        lastPub = now()
        Live.lastSent.value = lastPub
    }

    private fun pubPause() {
        val c = ch ?: return
        relay?.publish(c.t("l"), c.seal(JSONObject().put("t", "pz").put("until", Store.pauseUntil).put("ts", now())), retain = true, key = "l")
    }

    private fun send(sub: String, o: JSONObject) {
        val c = ch ?: return
        relay?.publish(c.t(sub), c.seal(o))
    }

    private fun handle(topic: String, bytes: ByteArray) {
        val c = ch ?: return
        val o = c.open(bytes) ?: return
        when (o.optString("t")) {
            "w" -> {
                val on = o.optBoolean("on")
                val fresh = abs(now() - o.optLong("ts")) < 120_000
                val was = watched()
                Live.watchedAt.value = if (on && fresh) now() else 0L
                if (!was && watched()) fixNow()
                reRequest()
            }
            "i" -> {
                o.optString("name").takeIf { it.isNotBlank() }?.let { Store.peerName = it }
                Store.peerColor = o.optInt("color", Store.peerColor)
                refresh()
            }
            "poke" -> {
                if (now() - o.optLong("ts") > 6 * 3600_000L) return
                Live.pokedAt.value = now()
                Notifs.poke(this, Store.peerName)
            }
            "h" -> history(o.optLong("since"))
            "seen" -> {
                if (now() - o.optLong("ts") > 6 * 3600_000L) return
                Live.sosSeenAt.value = now()
                Notifs.alert(this, Notifs.SOS, "${Store.peerName} çağrını gördü", "Yardım çağrın ulaştı")
            }
            "bye" -> {
                if (now() - o.optLong("ts") > 7 * 86_400_000L) return
                Notifs.alert(this, Notifs.INFO, "Takip bitti", "${Store.peerName} eşleşmeyi kaldırdı, konumun artık paylaşılmıyor")
                end(false)
            }
        }
    }

    private fun history(since: Long) {
        if (isPaused()) return
        scope.launch(Dispatchers.IO) {
            val from = maxOf(since, Tr.startOfDay(), now() - 86_400_000L)
            val pts = Store.readPts(from)
            if (pts.isEmpty()) return@launch
            pts.chunked(500).forEach { part ->
                val a = JSONArray()
                part.forEach { a.put(JSONArray().put(it.ts).put(it.lat).put(it.lng)) }
                send("h", JSONObject().put("t", "h").put("pts", a))
            }
        }
    }

    private fun ticker() = scope.launch {
        var wasWatched = false
        var wasPaused = isPaused()
        while (true) {
            delay(5_000)
            val w = watched()
            val p = isPaused()
            if (wasPaused && !p) resume()
            if (w != wasWatched) { reRequest(); refresh() }
            if (!p && !w && now() - lastPub > want() + 20_000) last?.let { fixNow() }
            wasWatched = w; wasPaused = p
        }
    }

    private fun outbox() = scope.launch {
        Live.outbox.collect { cmd ->
            when (cmd) {
                Cmd.Sos -> sos()
                is Cmd.Pause -> pause(cmd.until)
                Cmd.Resume -> resume()
                Cmd.Fine -> fine()
                Cmd.StopShare -> end(true)
                else -> {}
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun sos() {
        if (isPaused()) resume()
        sosUntil = now() + 15 * 60_000L
        Live.sosSentAt.value = now()
        Live.sosSeenAt.value = 0L
        reRequest(true)
        val (bat, _) = battery()
        val l = last
        send("e", JSONObject().put("t", "sos").put("ts", now()).put("lat", l?.lat ?: 0.0).put("lng", l?.lng ?: 0.0).put("bat", bat))
        runCatching {
            fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).addOnSuccessListener { x ->
                if (x != null) {
                    onFix(x, true)
                    send("e", JSONObject().put("t", "sos").put("ts", now()).put("lat", x.latitude).put("lng", x.longitude).put("bat", bat))
                }
            }
        }
    }

    private fun pause(until: Long) {
        Store.pauseUntil = until
        Live.myPaused.value = until
        pubPause()
        reRequest()
        refresh()
    }

    private fun resume() {
        Store.pauseUntil = 0L
        Live.myPaused.value = 0L
        curIv = 0L
        reRequest(true)
        fixNow()
        refresh()
    }

    private fun fine() {
        Notifs.cancel(this, Notifs.POKE)
        Live.pokedAt.value = 0L
        send("e", JSONObject().put("t", "fine").put("ts", now()))
    }

    private fun end(tell: Boolean) {
        val c = ch
        val r = relay
        if (c != null && r != null) {
            if (tell) r.publish(c.t("e"), c.seal(JSONObject().put("t", "bye").put("ts", now())))
            r.publish(c.t("l"), ByteArray(0), retain = true, key = "l")
            r.publish(c.t("p"), ByteArray(0), retain = true, key = "p")
        }
        fused.removeLocationUpdates(cb)
        scope.launch {
            delay(2500)
            Store.reset()
            Live.ended.value = true
            stopSelf()
        }
    }

    private fun notif() = if (isPaused())
        Notifs.sharing(this, "Moladasın", if (Store.pauseUntil == Long.MAX_VALUE) "Sen açana kadar konumun gizli" else "Konumun ${Tr.clock(Store.pauseUntil)} saatine kadar gizli", true)
    else Notifs.sharing(
        this,
        if (watched()) "${peer()} şu an haritaya bakıyor" else "Konumun paylaşılıyor",
        "${peer()} nerede olduğunu görebilir", false,
    )

    private fun peer() = Store.peerName.ifBlank { "Diğer telefon" }

    private fun refresh() {
        if (!running) return
        getSystemService(NotificationManager::class.java).notify(Notifs.FG, notif())
    }

    private fun watchNet() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { relay?.kick() }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb); netCb = cb }
    }

    override fun onDestroy() {
        running = false
        if (stepsOn) runCatching { getSystemService(SensorManager::class.java).unregisterListener(stepL) }
        runCatching { fused.removeLocationUpdates(cb) }
        netCb?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        relay?.stop()
        Live.conn.value = 0
        scope.cancel()
        super.onDestroy()
    }
}
