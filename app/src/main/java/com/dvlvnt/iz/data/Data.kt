package com.dvlvnt.iz.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Paylaşan telefonun gönderdiği konum. */
data class Loc(
    val lat: Double, val lng: Double, val acc: Float, val spd: Float, val brg: Float,
    val bat: Int, val chg: Boolean, val ts: Long, val fast: Boolean = false,
    /** Bugünkü adım (-1: adım sayar yok), son adım zamanı. */
    val stp: Int = -1, val sa: Long = 0,
) {
    val hasSteps get() = stp >= 0
    /** Son 45 sn içinde adım atıldı mı. */
    val walking get() = hasSteps && ts - sa < 45_000
    fun json(): JSONObject = JSONObject().put("t", "l").put("lat", lat).put("lng", lng)
        .put("acc", acc.toDouble()).put("spd", spd.toDouble()).put("brg", brg.toDouble())
        .put("bat", bat).put("chg", chg).put("ts", ts).put("fast", fast).put("stp", stp).put("sa", sa)

    companion object {
        fun of(o: JSONObject) = Loc(
            o.getDouble("lat"), o.getDouble("lng"), o.optDouble("acc", 0.0).toFloat(),
            o.optDouble("spd", 0.0).toFloat(), o.optDouble("brg", 0.0).toFloat(),
            o.optInt("bat", -1), o.optBoolean("chg"), o.optLong("ts"), o.optBoolean("fast"),
            o.optInt("stp", -1), o.optLong("sa"),
        )
    }
}

data class Pt(val ts: Long, val lat: Double, val lng: Double)

data class Zone(val id: String, val name: String, val lat: Double, val lng: Double, val r: Int) {
    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("lat", lat).put("lng", lng).put("r", r)
    companion object {
        fun of(o: JSONObject) = Zone(o.getString("id"), o.getString("name"), o.getDouble("lat"), o.getDouble("lng"), o.getInt("r"))
    }
}

object Geo {
    fun m(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double {
        val dLat = Math.toRadians(bLat - aLat)
        val dLng = Math.toRadians(bLng - aLng)
        val s = sin(dLat / 2).pow(2) + cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLng / 2).pow(2)
        return 2 * 6371000.0 * asin(sqrt(s.coerceIn(0.0, 1.0)))
    }
}

object Crypto {
    const val ALPH = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private val rnd = SecureRandom()

    fun newCode(): String = (1..9).map { ALPH[rnd.nextInt(ALPH.length)] }.joinToString("")
    fun norm(s: String): String = s.uppercase(Locale.ROOT).filter { it in ALPH }.take(9)
    fun pretty(c: String): String = c.chunked(3).joinToString("-")

    fun key(code: String): SecretKey {
        val spec = PBEKeySpec(code.toCharArray(), "iz.salt.v1".toByteArray(), 40000, 256)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    fun base(code: String): String {
        val h = MessageDigest.getInstance("SHA-256").digest("iz.topic.v1:$code".toByteArray())
        return "iz1/" + h.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun seal(key: SecretKey, plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return iv + c.doFinal(plain)
    }

    fun open(key: SecretKey, data: ByteArray): ByteArray? = runCatching {
        if (data.size < 29) return null
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
        c.doFinal(data, 12, data.size - 12)
    }.getOrNull()
}

/** Kodla şifrelenmiş kanal. Aynı kodu bilen iki telefon dışında kimse okuyamaz. */
class Chan(code: String) {
    private val key = Crypto.key(code)
    private val base = Crypto.base(code)
    fun t(s: String) = "$base/$s"
    fun seal(o: JSONObject): ByteArray = Crypto.seal(key, o.toString().toByteArray())
    fun open(b: ByteArray): JSONObject? =
        Crypto.open(key, b)?.let { runCatching { JSONObject(String(it)) }.getOrNull() }
}

object Store {
    private lateinit var p: SharedPreferences
    private lateinit var dir: File

    fun init(c: Context) {
        if (::p.isInitialized) return
        p = c.getSharedPreferences("iz", Context.MODE_PRIVATE)
        dir = c.filesDir
        if (p.getString("install", null) == null) p.edit().putString("install", UUID.randomUUID().toString().take(12)).apply()
    }

    private fun s(k: String, v: String?) = p.edit().putString(k, v).apply()

    val install: String get() = p.getString("install", "x")!!
    var role: String
        get() = p.getString("role", "")!!
        set(v) = s("role", v)
    var name: String
        get() = p.getString("name", "")!!
        set(v) = s("name", v)
    var color: Int
        get() = p.getInt("color", 0)
        set(v) = p.edit().putInt("color", v).apply()
    var code: String?
        get() = p.getString("code", null)
        set(v) = s("code", v)
    var peerName: String
        get() = p.getString("peer", "")!!
        set(v) = s("peer", v)
    var peerColor: Int
        get() = p.getInt("pcolor", 0)
        set(v) = p.edit().putInt("pcolor", v).apply()
    var paired: Boolean
        get() = p.getBoolean("paired", false)
        set(v) = p.edit().putBoolean("paired", v).apply()
    var pauseUntil: Long
        get() = p.getLong("pause", 0)
        set(v) = p.edit().putLong("pause", v).apply()
    var batWarned: Boolean
        get() = p.getBoolean("batw", false)
        set(v) = p.edit().putBoolean("batw", v).apply()
    var trailOn: Boolean
        get() = p.getBoolean("trail", true)
        set(v) = p.edit().putBoolean("trail", v).apply()

    fun long(k: String) = p.getLong(k, 0L)
    fun long(k: String, v: Long) = p.edit().putLong(k, v).apply()

    var zones: List<Zone>
        get() = runCatching {
            val a = JSONArray(p.getString("zones", "[]"))
            (0 until a.length()).map { Zone.of(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        set(v) = s("zones", JSONArray().apply { v.forEach { put(it.json()) } }.toString())

    var zoneIn: Map<String, Boolean>
        get() = runCatching {
            val o = JSONObject(p.getString("zin", "{}")!!)
            o.keys().asSequence().associateWith { o.getBoolean(it) }
        }.getOrDefault(emptyMap())
        set(v) = s("zin", JSONObject(v as Map<*, *>).toString())

    /** Eşleşmeyi tamamen sıfırlar; ad ve renk kalır. */
    fun reset() {
        p.edit().remove("role").remove("code").remove("peer").remove("pcolor").remove("paired")
            .remove("pause").remove("batw").remove("zin").apply()
        trailFile().delete()
    }

    // ---- Yol kaydı (her iki rolde de kendi dosyası) ----
    fun trailFile() = File(dir, "trail.csv")

    fun addPt(pt: Pt) = runCatching { trailFile().appendText("${pt.ts},${pt.lat},${pt.lng}\n") }

    fun readPts(since: Long): List<Pt> = runCatching {
        val f = trailFile()
        if (!f.exists()) return emptyList()
        f.readLines().mapNotNull { l ->
            val x = l.split(',')
            if (x.size != 3) null else Pt(x[0].toLong(), x[1].toDouble(), x[2].toDouble())
        }.filter { it.ts >= since }
    }.getOrDefault(emptyList())

    /** 2 günden eski noktaları siler. */
    fun pruneTrail() {
        val keep = readPts(System.currentTimeMillis() - 2 * 86_400_000L)
        runCatching { trailFile().writeText(keep.joinToString("") { "${it.ts},${it.lat},${it.lng}\n" }) }
    }

    fun writePts(pts: List<Pt>) =
        runCatching { trailFile().writeText(pts.joinToString("") { "${it.ts},${it.lat},${it.lng}\n" }) }
}

object Tr {
    private val loc = Locale("tr", "TR")
    fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
        val s = ((now - ms) / 1000).coerceAtLeast(0)
        return when {
            s < 10 -> "az önce"
            s < 60 -> "$s sn önce"
            s < 3600 -> "${s / 60} dk önce"
            s < 86400 -> "${s / 3600} sa önce"
            else -> SimpleDateFormat("d MMM HH:mm", loc).format(Date(ms))
        }
    }
    fun clock(ms: Long): String = SimpleDateFormat("HH:mm", loc).format(Date(ms))
    fun dur(ms: Long): String {
        val m = (ms / 60000).coerceAtLeast(1)
        return if (m < 60) "$m dk" else if (m % 60 == 0L) "${m / 60} sa" else "${m / 60} sa ${m % 60} dk"
    }
    fun startOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    fun upper(s: String) = s.uppercase(loc)
}
