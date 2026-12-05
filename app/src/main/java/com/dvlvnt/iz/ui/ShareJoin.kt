package com.dvlvnt.iz.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dvlvnt.iz.data.Chan
import com.dvlvnt.iz.data.Crypto
import com.dvlvnt.iz.data.Store
import com.dvlvnt.iz.net.Relay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private data class Admin(val name: String, val color: Int)

/** Kod gerçekten var mı? Yöneticinin şifreli tanıtım mesajını bekler. */
private suspend fun lookup(code: String): Admin? = withContext(Dispatchers.IO) {
    val ch = Chan(code)
    val got = CompletableDeferred<Admin>()
    val r = Relay("iz-" + Store.install + "-j" + System.currentTimeMillis() % 10000, clean = true, onMsg = { _, b ->
        val o = ch.open(b)
        if (o != null && o.optString("t") == "i") got.complete(Admin(o.optString("name"), o.optInt("color")))
    })
    r.subscribe(ch.t("i"))
    r.start()
    val a = withTimeoutOrNull(15_000) { got.await() }
    r.stop()
    a
}

/** Paylaşan: kodu yaz, kimin göreceğini gör, onayla. */
@Composable
fun ShareJoin(onDone: () -> Unit, onBack: () -> Unit) {
    var step by remember { mutableIntStateOf(0) } // 0 kod, 1 onay
    var admin by remember { mutableStateOf<Admin?>(null) }
    var code by remember { mutableStateOf("") }
    Screen {
        AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "j") { s ->
            when (s) {
                0 -> CodeStep(onBack) { c, a -> code = c; admin = a; step = 1 }
                else -> Consent(admin!!, onNo = { step = 0 }) {
                    Store.code = code
                    Store.peerName = admin!!.name
                    Store.peerColor = admin!!.color
                    Store.paired = true
                    onDone()
                }
            }
        }
    }
}

@Composable
private fun CodeStep(onBack: () -> Unit, onFound: (String, Admin) -> Unit) {
    var tf by remember { mutableStateOf(TextFieldValue("")) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    val code = Crypto.norm(tf.text)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Gap(8.dp)
        Bean(bean(Store.color), 130.dp, mood = if (busy) BeanArt.LOOK else if (err != null) BeanArt.SLEEPY else BeanArt.HAPPY, hop = busy)
        Text("Kodu yaz", style = T.h1)
        Gap(6.dp)
        Text("Takip edecek telefonda görünen 9 harfli kod.", style = T.body.copy(color = C.Soft), textAlign = TextAlign.Center)
        Gap(24.dp)
        BasicTextField(
            tf,
            { v ->
                val n = Crypto.norm(v.text)
                tf = TextFieldValue(n, TextRange(n.length)); err = null
            },
            singleLine = true,
            cursorBrush = SolidColor(Color.Transparent),
            textStyle = T.h1.copy(color = Color.Transparent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
            modifier = Modifier.focusRequester(fr),
            decorationBox = { _ ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (g in 0..2) {
                        Row(
                            Modifier.sticker(radius = 18.dp, lift = 3.dp, color = listOf(C.GumL, C.SunL, C.MintL)[g])
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            for (k in 0..2) {
                                val i = g * 3 + k
                                val ch = code.getOrNull(i)
                                val cur = i == code.length
                                Box(
                                    Modifier.width(24.dp).height(40.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (ch != null) Text(ch.toString(), style = T.h1.copy(fontSize = 30.sp))
                                    else Box(Modifier.width(14.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (cur) C.Gum else C.Ink.copy(alpha = 0.15f)).align(Alignment.BottomCenter))
                                }
                            }
                        }
                    }
                }
            },
        )
        Gap(14.dp)
        if (err != null) {
            Text(err!!, style = T.bodyB.copy(color = C.TomatoD), textAlign = TextAlign.Center)
            Gap(8.dp)
        }
        Gap(14.dp)
        Candy(
            if (busy) "Aranıyor…" else "Bağlan",
            {
                busy = true; err = null
                scope.launch {
                    val a = lookup(code)
                    busy = false
                    if (a == null) err = "Bu kodu bulamadım. Diğer telefonda kod ekranı açık ve internet var mı?"
                    else onFound(code, a)
                }
            },
            Modifier.fillMaxWidth(), enabled = code.length == 9 && !busy, color = C.Mint, dark = C.MintD,
        )
        Gap(8.dp)
        TextButton(onClick = onBack) { Text("Geri dön", style = T.bodyB.copy(color = C.Soft)) }
    }
}

@Composable
private fun Consent(admin: Admin, onNo: () -> Unit, onYes: () -> Unit) {
    var denied by remember { mutableStateOf(false) }

    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onYes() }
    val steps = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) else onYes()
    }
    val loc = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) {
            when {
                Build.VERSION.SDK_INT >= 29 -> steps.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                Build.VERSION.SDK_INT >= 33 -> notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> onYes()
            }
        } else denied = true
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy((-12).dp), verticalAlignment = Alignment.Bottom) {
                Bean(bean(admin.color), 110.dp, mood = BeanArt.LOOK)
                Bean(bean(Store.color), 92.dp)
            }
        }
        Gap(4.dp)
        Text("${admin.name} seni haritada görmek istiyor", style = T.h1)
        Gap(8.dp)
        Text("Kabul edersen ${admin.name} şunları görebilir:", style = T.body.copy(color = C.Soft))
        Gap(16.dp)
        Column(Modifier.fillMaxWidth().sticker().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Line(Icons.Rounded.MyLocation, "Canlı konumun", "Hareket ederken sık, dururken seyrek gönderilir", C.Gum, C.GumL)
            Line(Icons.Rounded.Timeline, "Bugünkü yolun", "Gün içinde geçtiğin yerler", C.Grape, Color(0xFFEDE6FF))
            Line(Icons.Rounded.BatteryFull, "Pil durumun", "Pil azalınca haber alır", C.MintD, C.MintL)
            Line(Icons.AutoMirrored.Rounded.DirectionsWalk, "Adımların", "Yürüyor mu duruyor mu, bugün kaç adım", C.SunD, C.SunL)
        }
        Gap(16.dp)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(C.SunL).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Line(Icons.Rounded.Visibility, "Bakınca bilirsin", "${admin.name} haritayı açtığında sana söylerim", C.SunD, Color.White)
            Line(Icons.Rounded.Pause, "Kontrol sende", "İstediğin an mola verir ya da tamamen kapatırsın", C.SunD, Color.White)
        }
        Gap(22.dp)
        if (denied) {
            Text("Konum izni olmadan paylaşamam. Ayarlardan İz için konuma izin verebilirsin.", style = T.bodyB.copy(color = C.TomatoD))
            Gap(12.dp)
        }
        Candy(
            "Kabul et ve paylaş",
            {
                loc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            Modifier.fillMaxWidth(),
        )
        Gap(6.dp)
        TextButton(onClick = onNo, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Vazgeç", style = T.bodyB.copy(color = C.Soft))
        }
    }
}

@Composable
private fun Line(icon: ImageVector, title: String, sub: String, tint: Color, bg: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(bg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = T.bodyB)
            Text(sub, style = T.small)
        }
    }
}
