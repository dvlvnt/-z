package com.dvlvnt.iz.svc

import com.dvlvnt.iz.data.Loc
import com.dvlvnt.iz.data.Pt
import com.dvlvnt.iz.data.Zone
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

sealed interface Cmd {
    // yönetici
    data object Poke : Cmd
    data object History : Cmd
    data object SeenSos : Cmd
    data object Unpair : Cmd
    data object PublishZones : Cmd
    // paylaşan
    data object Sos : Cmd
    data class Pause(val until: Long) : Cmd
    data object Resume : Cmd
    data object Fine : Cmd
    data object StopShare : Cmd
}

data class Sos(val ts: Long, val lat: Double, val lng: Double, val bat: Int)

/** Servisler ile ekranlar arasındaki canlı durum. */
object Live {
    val conn = MutableStateFlow(0)
    val outbox = MutableSharedFlow<Cmd>(extraBufferCapacity = 32)

    // --- yönetici tarafı ---
    val loc = MutableStateFlow<Loc?>(null)
    val pausedUntil = MutableStateFlow(0L)
    val trail = MutableStateFlow<List<Pt>>(emptyList())
    val address = MutableStateFlow<String?>(null)
    val stillSince = MutableStateFlow(0L)
    val sos = MutableStateFlow<Sos?>(null)
    val joined = MutableStateFlow(0L)
    val watching = MutableStateFlow(false)
    val fineAt = MutableStateFlow(0L)
    val zones = MutableStateFlow<List<Zone>>(emptyList())
    val bye = MutableStateFlow(false)

    // --- paylaşan tarafı ---
    val watchedAt = MutableStateFlow(0L)
    val lastSent = MutableStateFlow(0L)
    val pokedAt = MutableStateFlow(0L)
    val sosSentAt = MutableStateFlow(0L)
    val sosSeenAt = MutableStateFlow(0L)
    val myPaused = MutableStateFlow(0L)
    val ended = MutableStateFlow(false)
    val gpsOk = MutableStateFlow(true)
}
