package com.dvlvnt.iz.svc

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Geocoder
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dvlvnt.iz.data.Chan
import com.dvlvnt.iz.data.Geo
import com.dvlvnt.iz.data.Loc
import com.dvlvnt.iz.data.Pt
import com.dvlvnt.iz.data.Store
import com.dvlvnt.iz.data.Tr
import com.dvlvnt.iz.net.Relay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Yönetici telefon: diğer telefonu dinler, uyarıları gösterir. */
class WatchService : Service() {
    companion object {
        @Volatile var running = false
        fun start(c: Context) = runCatching {
            ContextCompat.startForegroundService(c, Intent(c, WatchService::class.java))
        }
        fun stop(c: Context) { c.stopService(Intent(c, WatchService::class.java)) }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var ch: Chan? = null
    private var relay: Relay? = null
    private var anchor: Loc? = null
    private var geoAt: Loc? = null
    private var netCb: ConnectivityManager.NetworkCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifs.channels(this)
        running = true
        ServiceCompat.startForeground(
            this, Notifs.FG, Notifs.watching(this, fgText()),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        val code = Store.code
        if (code == null) { stopSelf(); return }
        curCode = code
        session = scope.launch { boot(code) }
    }

    private var session: Job? = null
    private var curCode: String? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = Store.code
        if (code != null && code != curCode && !unpairing) {
            relay?.stop(); relay = null; ch = null
            session?.cancel()
            curCode = code
            session = scope.launch { boot(code) }
        }
        return START_STICKY
    }

    private fun fgText() = if (Store.paired && Store.peerName.isNotBlank()) "${Store.peerName} takipte" else "Diğer telefon bekleniyor"

    private fun refreshFg() {
        getSystemService(NotificationManager::class.java).notify(Notifs.FG, Notifs.watching(this, fgText()))
    }

    private suspend fun boot(code: String) = coroutineScope {
        curCode = code
        Live.zones.value = Store.zones
        Live.trail.value = Store.readPts(Tr.startOfDay())
        refreshFg()
        Store.pruneTrail()
        val c = Chan(code)
        ch = c
        val r = Relay("iz-" + Store.install + "-a", clean = false, onMsg = { t, b -> handle(t, b) }, onUp = { Live.conn.value = it })
        relay = r
        listOf("l", "e", "p", "h").forEach { r.subscribe(c.t(it)) }
        r.start()
        r.publish(c.t("i"), c.seal(JSONObject().put("t", "i").put("name", Store.name).put("color", Store.color)), retain = true, key = "i")
        if (netCb == null) watchNet()

        launch {
            Live.watching.collectLatest { on ->
                if (on) {
                    while (true) { pubWatch(true); delay(40_000) }
                } else pubWatch(false)
            }
        }
        launch {
            Live.outbox.collect { cmd ->
                when (cmd) {
                    Cmd.Poke -> send("a", JSONObject().put("t", "poke").put("ts", now()))
                    Cmd.History -> {
                        val since = Live.trail.value.lastOrNull()?.ts?.plus(1) ?: Tr.startOfDay()
                        send("a", JSONObject().put("t", "h").put("since", since))
                    }
                    Cmd.SeenSos -> {
                        Ringer.stop(); Notifs.cancel(this@WatchService, Notifs.SOS)
                        Live.sos.value = null
                        send("a", JSONObject().put("t", "seen").put("ts", now()))
                    }
                    Cmd.Unpair -> unpair()
                    else -> {}
                }
            }
        }
    }

    private fun now() = System.currentTimeMillis()

    private fun send(sub: String, o: JSONObject) {
        val c = ch ?: return
        relay?.publish(c.t(sub), c.seal(o))
    }

    private fun pubWatch(on: Boolean) {
        val c = ch ?: return
        relay?.publish(c.t("c"), c.seal(JSONObject().put("t", "w").put("on", on).put("ts", now())), retain = true, key = "c")
    }

    private fun handle(topic: String, bytes: ByteArray) {
        val c = ch ?: return
        val o = c.open(bytes) ?: return
        when (o.optString("t")) {
            "l" -> onLoc(Loc.of(o))
            "pz" -> {
                val until = o.optLong("until")
                Live.pausedUntil.value = if (until > now()) until else 0L
            }
            "hi" -> {
                val name = o.optString("name").ifBlank { "Diğer telefon" }
                val first = !Store.paired || Store.peerName != name
                Store.peerName = name
                Store.peerColor = o.optInt("color", 0)
                Store.paired = true
                Live.bye.value = false
                Live.joined.value = now()
                refreshFg()
                if (first) Notifs.alert(this, Notifs.INFO, "$name bağlandı", "Artık haritada görebilirsin")
            }
            "sos" -> {
                if (now() - o.optLong("ts") > 3 * 3600_000L) return
                val s = Sos(o.optLong("ts"), o.optDouble("lat"), o.optDouble("lng"), o.optInt("bat", -1))
                Live.sos.value = s
                Notifs.sos(this, Store.peerName)
                Ringer.start(this)
            }
            "fine" -> {
                Live.fineAt.value = now()
                Notifs.alert(this, Notifs.POKE, "${Store.peerName}: İyiyim", "Dürtmene cevap verdi")
            }
            "bye" -> {
                if (now() - o.optLong("ts", now()) > 7 * 86_400_000L) return
                Live.bye.value = true
                Notifs.alert(this, Notifs.INFO, "Paylaşım bitti", "${Store.peerName} konum paylaşımını kapattı")
            }
            "h" -> {
                val a = o.optJSONArray("pts") ?: JSONArray()
                val add = (0 until a.length()).map { val x = a.getJSONArray(it); Pt(x.getLong(0), x.getDouble(1), x.getDouble(2)) }
                mergeTrail(add)
            }
        }
    }

    private fun mergeTrail(add: List<Pt>) {
        if (add.isEmpty()) return
        val today = Tr.startOfDay()
        val all = (Live.trail.value + add).filter { it.ts >= today }.distinctBy { it.ts }.sortedBy { it.ts }
        Live.trail.value = all
        Store.writePts(Store.readPts(today - 86_400_000L).filter { it.ts < today } + all)
    }

    private fun onLoc(l: Loc) {
        Live.pausedUntil.value = 0L
        val prev = Live.loc.value
        if (prev != null && l.ts < prev.ts) return
        Live.loc.value = l

        // yol
        val last = Live.trail.value.lastOrNull()
        val still = l.hasSteps && !l.walking && l.spd < 2.6f
        if (last == null || !still && Geo.m(last.lat, last.lng, l.lat, l.lng) > 8 && l.acc < 80) {
            val p = Pt(l.ts, l.lat, l.lng)
            if (l.ts >= Tr.startOfDay()) {
                Live.trail.value = Live.trail.value + p
                Store.addPt(p)
            }
        }

        // duruyor mu
        val a = anchor
        val moved = if (l.hasSteps) l.walking || l.spd > 2.6f || (a != null && Geo.m(a.lat, a.lng, l.lat, l.lng) > 150)
        else l.spd > 1.2f || (a != null && Geo.m(a.lat, a.lng, l.lat, l.lng) > 60)
        if (a == null || moved) {
            anchor = l
            Live.stillSince.value = l.ts
        }

        zones(l)
        battery(l)
        geocode(l)
    }

    private fun zones(l: Loc) {
        val zs = Live.zones.value
        if (zs.isEmpty() || l.acc > 150) return
        val state = Store.zoneIn.toMutableMap()
        var changed = false
        zs.forEach { z ->
            val d = Geo.m(z.lat, z.lng, l.lat, l.lng)
            val was = state[z.id]
            val inside = when (was) {
                true -> d < z.r + 40
                else -> d < z.r
            }
            if (was == null) { state[z.id] = inside; changed = true; return@forEach }
            if (inside != was) {
                state[z.id] = inside; changed = true
                val n = Store.peerName
                if (inside) Notifs.alert(this, 100 + (z.id.hashCode() and 0x3ff), "${z.name} bölgesine vardı", "$n şu an ${z.name} bölgesinde")
                else Notifs.alert(this, 100 + (z.id.hashCode() and 0x3ff), "${z.name} bölgesinden ayrıldı", "$n ${z.name} bölgesinden çıktı")
            }
        }
        if (changed) Store.zoneIn = state
    }

    private fun battery(l: Loc) {
        if (l.bat in 0..15 && !l.chg && !Store.batWarned) {
            Store.batWarned = true
            Notifs.alert(this, Notifs.BAT, "Pili azalıyor", "${Store.peerName} telefonunda %${l.bat} pil kaldı")
        } else if (l.bat > 25 || l.chg) Store.batWarned = false
    }

    private fun geocode(l: Loc) {
        val g = geoAt
        if (g != null && Geo.m(g.lat, g.lng, l.lat, l.lng) < 60) return
        geoAt = l
        if (!Geocoder.isPresent()) return
        scope.launch(Dispatchers.IO) {
            val txt = withTimeoutOrNull(8000) {
                runCatching {
                    @Suppress("DEPRECATION")
                    Geocoder(this@WatchService, Locale("tr", "TR")).getFromLocation(l.lat, l.lng, 1)?.firstOrNull()
                }.getOrNull()?.let { a ->
                    val street = listOfNotNull(a.thoroughfare, a.subThoroughfare).joinToString(" ").ifBlank { null }
                    val area = a.subLocality ?: a.locality ?: a.subAdminArea
                    listOfNotNull(street, area).distinct().joinToString(", ").ifBlank { a.getAddressLine(0) }
                }
            }
            if (txt != null) Live.address.value = txt
        }
    }

    @Volatile private var unpairing = false

    private fun unpair() {
        if (unpairing) return
        unpairing = true
        val old = curCode
        val c = ch
        val r = relay
        if (c != null && r != null) {
            r.publish(c.t("a"), c.seal(JSONObject().put("t", "bye").put("ts", now())))
            r.publish(c.t("i"), ByteArray(0), retain = true, key = "i")
            r.publish(c.t("c"), ByteArray(0), retain = true, key = "c")
        }
        Live.loc.value = null; Live.trail.value = emptyList(); Live.address.value = null
        Live.sos.value = null; Live.bye.value = false
        scope.launch {
            delay(2500)
            r?.stop(); relay = null; ch = null
            session?.cancel()
            unpairing = false
            val code = Store.code
            if (Store.role == "admin" && code != null && code != old) { curCode = code; session = scope.launch { boot(code) } }
            else { curCode = null; stopSelf() }
        }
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
        netCb?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        relay?.stop()
        Live.conn.value = 0
        scope.cancel()
        super.onDestroy()
    }
}
