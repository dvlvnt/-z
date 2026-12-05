package com.dvlvnt.iz.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.random.Random

/**
 * Küçük bir MQTT 3.1.1 istemcisi (TLS, QoS 0/1, retained).
 * Hesap yok, anahtar yok: herkese açık sunucuda yalnızca şifreli bayt taşınır.
 */
class Mqtt(
    private val host: String,
    private val port: Int,
    private val clientId: String,
    private val clean: Boolean,
    private val onMsg: (String, ByteArray) -> Unit,
    private val onState: () -> Unit,
) {
    private class Pub(val topic: String, val payload: ByteArray, val qos: Int, val retain: Boolean, val id: Int)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var sock: Socket? = null
    @Volatile private var out: OutputStream? = null
    @Volatile var up = false
        private set
    private val subs = CopyOnWriteArraySet<String>()
    private val lock = Any()
    private val pend = LinkedHashMap<String, Pub>()
    private val ids = AtomicInteger(Random.nextInt(1, 30000))

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch { run() }
    }

    fun stop() {
        job?.cancel(); job = null
        runCatching { send(byteArrayOf(0xE0.toByte(), 0)) }
        drop()
    }

    fun close() { stop(); scope.cancel() }

    /** Ağ değişince hemen yeniden bağlansın diye. */
    fun kick() { if (!up) drop() }

    fun subscribe(topic: String) {
        subs += topic
        if (up) runCatching { sendSub(topic) }.onFailure { drop() }
    }

    /** key verilirse aynı anahtarlı bekleyen eski mesajın yerine geçer (son konum gibi). */
    fun publish(topic: String, payload: ByteArray, qos: Int = 1, retain: Boolean = false, key: String? = null) {
        val id = if (qos > 0) nextId() else 0
        val p = Pub(topic, payload, qos, retain, id)
        if (qos > 0) synchronized(lock) {
            val k = key ?: "#$id"
            pend.remove(k)
            pend[k] = p
            while (pend.size > 60) pend.remove(pend.keys.first())
        }
        if (up) runCatching { sendPub(p, false) }.onFailure { drop() }
    }

    private fun nextId(): Int {
        val v = ids.incrementAndGet()
        if (v >= 65000) ids.set(1)
        return (v % 65000).coerceAtLeast(1)
    }

    private suspend fun run() {
        var back = 2000L
        while (currentCoroutineContext().isActive) {
            try {
                val inp = open()
                back = 2000L
                read(inp)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
            drop()
            delay(back + Random.nextLong(1500))
            back = (back * 2).coerceAtMost(60_000)
        }
    }

    private fun open(): DataInputStream {
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), 15_000)
        raw.soTimeout = 20_000
        val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw, host, port, true) as SSLSocket
        ssl.startHandshake()
        if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, ssl.session)) {
            ssl.close(); throw IOException("sertifika")
        }
        ssl.soTimeout = 80_000
        sock = ssl
        out = BufferedOutputStream(ssl.outputStream)
        val body = ByteArrayOutputStream().apply {
            str("MQTT"); write(4); write(if (clean) 0x02 else 0x00); write(0); write(40)
            str(clientId)
        }.toByteArray()
        send(packet(0x10, body))
        val inp = DataInputStream(BufferedInputStream(ssl.inputStream))
        val (h, b) = readPkt(inp)
        if (h and 0xF0 != 0x20 || b.size < 2 || b[1].toInt() != 0) throw IOException("bağlantı reddedildi")
        up = true
        onState()
        subs.forEach { sendSub(it) }
        synchronized(lock) { pend.values.toList() }.forEach { sendPub(it, true) }
        val me = ssl
        scope.launch {
            while (up && sock === me) {
                delay(30_000)
                if (sock === me) runCatching { send(byteArrayOf(0xC0.toByte(), 0)) }
            }
        }
        return inp
    }

    private fun read(inp: DataInputStream) {
        while (true) {
            val (h, b) = readPkt(inp)
            when (h and 0xF0) {
                0x30 -> {
                    val qos = (h shr 1) and 3
                    val tl = ((b[0].toInt() and 0xff) shl 8) or (b[1].toInt() and 0xff)
                    val topic = String(b, 2, tl)
                    var i = 2 + tl
                    var id = 0
                    if (qos > 0) {
                        id = ((b[i].toInt() and 0xff) shl 8) or (b[i + 1].toInt() and 0xff); i += 2
                    }
                    val payload = b.copyOfRange(i, b.size)
                    if (qos == 1) send(byteArrayOf(0x40, 2, (id shr 8).toByte(), id.toByte()))
                    if (qos == 2) send(byteArrayOf(0x50, 2, (id shr 8).toByte(), id.toByte()))
                    runCatching { onMsg(topic, payload) }
                }
                0x40 -> {
                    val id = ((b[0].toInt() and 0xff) shl 8) or (b[1].toInt() and 0xff)
                    synchronized(lock) { pend.entries.firstOrNull { it.value.id == id }?.let { pend.remove(it.key) } }
                }
                0x60 -> { // PUBREL
                    val id = ((b[0].toInt() and 0xff) shl 8) or (b[1].toInt() and 0xff)
                    send(byteArrayOf(0x70, 2, (id shr 8).toByte(), id.toByte()))
                }
            }
        }
    }

    private fun readPkt(inp: DataInputStream): Pair<Int, ByteArray> {
        val h = inp.read()
        if (h < 0) throw EOFException()
        var mul = 1
        var len = 0
        while (true) {
            val b = inp.read()
            if (b < 0) throw EOFException()
            len += (b and 127) * mul
            if (b and 128 == 0) break
            mul *= 128
            if (mul > 128 * 128 * 128) throw IOException("bozuk paket")
        }
        val buf = ByteArray(len)
        inp.readFully(buf)
        return h to buf
    }

    private fun sendSub(topic: String) {
        val body = ByteArrayOutputStream().apply {
            val id = nextId(); write(id shr 8); write(id and 0xff); str(topic); write(1)
        }.toByteArray()
        send(packet(0x82, body))
    }

    private fun sendPub(p: Pub, dup: Boolean) {
        val h = 0x30 or (if (dup && p.qos > 0) 0x08 else 0) or (p.qos shl 1) or (if (p.retain) 1 else 0)
        val body = ByteArrayOutputStream().apply {
            str(p.topic)
            if (p.qos > 0) { write(p.id shr 8); write(p.id and 0xff) }
            write(p.payload)
        }.toByteArray()
        send(packet(h, body))
    }

    private fun send(bytes: ByteArray) {
        synchronized(this) {
            val o = out ?: throw IOException("bağlı değil")
            o.write(bytes); o.flush()
        }
    }

    private fun drop() {
        val was = up || sock != null
        up = false
        runCatching { sock?.close() }
        sock = null; out = null
        if (was) onState()
    }

    private fun packet(h: Int, body: ByteArray): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(h)
        var len = body.size
        do {
            var d = len % 128
            len /= 128
            if (len > 0) d = d or 128
            o.write(d)
        } while (len > 0)
        o.write(body)
        return o.toByteArray()
    }

    private fun ByteArrayOutputStream.str(s: String) {
        val b = s.toByteArray()
        write(b.size shr 8); write(b.size and 0xff); write(b)
    }
}

/**
 * İki herkese açık sunucuya aynı anda bağlanır; biri çökerse diğeri taşır.
 * Aynı mesaj iki yoldan gelirse bir kez işlenir.
 */
class Relay(clientId: String, clean: Boolean, private val onMsg: (String, ByteArray) -> Unit, onUp: (Int) -> Unit = {}) {
    private val seen = object : LinkedHashMap<Int, Boolean>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Boolean>?) = size > 400
    }
    private val list: List<Mqtt> = listOf("broker.emqx.io" to 8883, "broker.hivemq.com" to 8883).map { (h, p) ->
        Mqtt(h, p, clientId, clean, ::recv) { onUp(count()) }
    }

    private fun recv(t: String, b: ByteArray) {
        if (b.isEmpty()) return
        val k = b.contentHashCode() * 31 + t.hashCode()
        synchronized(seen) { if (seen.put(k, true) != null) return }
        onMsg(t, b)
    }

    fun count() = list.count { it.up }
    fun start() = list.forEach { it.start() }
    fun stop() = list.forEach { it.close() }
    fun kick() = list.forEach { it.kick() }
    fun subscribe(t: String) = list.forEach { it.subscribe(t) }
    fun publish(t: String, b: ByteArray, qos: Int = 1, retain: Boolean = false, key: String? = null) =
        list.forEach { it.publish(t, b, qos, retain, key) }
}
