package com.dvlvnt.iz.ui

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dvlvnt.iz.data.Crypto
import com.dvlvnt.iz.data.Store
import com.dvlvnt.iz.svc.Live
import kotlinx.coroutines.delay

/** Yönetici: kod gösterir, diğer telefonun bağlanmasını bekler. */
@Composable
fun AdminPair(onPaired: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val code = remember { Store.code ?: Crypto.newCode().also { Store.code = it } }
    val conn by Live.conn.collectAsState()
    val joined by Live.joined.collectAsState()
    val start = remember { System.currentTimeMillis() }
    var party by remember { mutableStateOf(false) }
    val clip = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(joined) {
        if (joined > start - 5_000 && Store.paired) {
            party = true
            delay(1800)
            onPaired()
        }
    }
    LaunchedEffect(copied) { if (copied) { delay(1600); copied = false } }

    Screen {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Gap(8.dp)
            Box(Modifier.size(190.dp), contentAlignment = Alignment.Center) {
                Row(horizontalArrangement = Arrangement.spacedBy((-14).dp), verticalAlignment = Alignment.Bottom) {
                    Bean(bean(Store.color), 120.dp, mood = if (party) BeanArt.LOVE else BeanArt.LOOK)
                    val s by animateFloatAsState(if (party) 1f else 0.0f, spring(dampingRatio = 0.4f), label = "b")
                    if (party) Bean(bean(Store.peerColor), 100.dp, Modifier.scale(s), mood = BeanArt.LOVE)
                }
                if (party) HeartBurst(key = joined)
            }
            if (party) {
                Text("${Store.peerName} bağlandı!", style = T.h1, textAlign = TextAlign.Center)
                Gap(6.dp)
                Text("Harita açılıyor…", style = T.body.copy(color = C.Soft))
                return@Column
            }
            Text("Kodun hazır", style = T.h1)
            Gap(6.dp)
            Text(
                "Diğer telefonda İz'i aç, “Konumumu paylaşacağım” seç ve bu kodu yaz.",
                style = T.body.copy(color = C.Soft), textAlign = TextAlign.Center,
            )
            Gap(24.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                code.chunked(3).forEachIndexed { gi, g ->
                    Row(
                        Modifier.sticker(radius = 20.dp, color = listOf(C.GumL, C.SunL, C.MintL)[gi]).padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        g.forEach { ch ->
                            Text(
                                ch.toString(),
                                style = T.h1.copy(fontSize = 32.sp, letterSpacing = 1.sp),
                                modifier = Modifier.width(24.dp), textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            Gap(22.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Candy(
                    if (copied) "Kopyalandı" else "Kopyala",
                    { clip.setText(AnnotatedString(Crypto.pretty(code))); copied = true },
                    color = C.Card, dark = C.Line, textColor = C.Ink, icon = Icons.Rounded.ContentCopy,
                )
                Candy(
                    "Gönder", {
                        val i = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "İz eşleşme kodum: ${Crypto.pretty(code)}")
                        ctx.startActivity(Intent.createChooser(i, "Kodu gönder"))
                    },
                    icon = Icons.Rounded.Share,
                )
            }
            Gap(30.dp)
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(C.Card).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dots(if (conn > 0) C.Mint else C.Sun)
                Spacer(Modifier.width(12.dp))
                Text(
                    if (conn > 0) "Diğer telefon bekleniyor" else "İnternete bağlanıyor",
                    style = T.bodyB,
                )
            }
            Gap(16.dp)
            Text(
                "Kod yalnızca bu iki telefonda işe yarar. Konumlar bu koddan türeyen bir anahtarla şifrelenir.",
                style = T.small, textAlign = TextAlign.Center,
            )
            Gap(18.dp)
            TextButton(onClick = onBack) { Text("Geri dön", style = T.bodyB.copy(color = C.Soft)) }
        }
    }
}
