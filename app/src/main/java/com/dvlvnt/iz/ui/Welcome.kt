package com.dvlvnt.iz.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.dvlvnt.iz.data.Store

/** İlk açılış: ad, renk ve rol. */
@Composable
fun Welcome(onRole: (String) -> Unit) {
    var step by remember { mutableIntStateOf(if (Store.name.isBlank()) 0 else 1) }
    Screen {
        AnimatedContent(
            step,
            transitionSpec = {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
            },
            label = "step",
        ) { s ->
            if (s == 0) NameStep { step = 1 } else RoleStep(onRole)
        }
    }
}

@Composable
private fun NameStep(done: () -> Unit) {
    var name by remember { mutableStateOf(Store.name) }
    var color by remember { mutableIntStateOf(Store.color) }
    val focus = LocalFocusManager.current
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
    ) {
        Gap(12.dp)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Bean(bean(color), 150.dp, hop = true)
        }
        Gap(8.dp)
        Text("Merhaba!", style = T.hero)
        Gap(6.dp)
        Text("Ben İz. Sevdiklerinin nerede olduğunu görmeni sağlarım. Önce seni tanıyalım.", style = T.body.copy(color = C.Soft))
        Gap(26.dp)
        Field("Adın") {
            BasicTextField(
                name, { if (it.length <= 20) name = it },
                singleLine = true,
                textStyle = T.h3,
                cursorBrush = SolidColor(C.Gum),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().sticker(radius = 22.dp, lift = 3.dp).padding(horizontal = 18.dp, vertical = 14.dp),
                decorationBox = { inner ->
                    Box {
                        if (name.isEmpty()) Text("Örneğin Levent", style = T.h3.copy(color = C.Line))
                        inner()
                    }
                },
            )
        }
        Gap(22.dp)
        Field("Fasulyenin rengi") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Beans.forEachIndexed { i, c ->
                    val sel = i == color
                    val s by animateFloatAsState(if (sel) 1.12f else 1f, spring(dampingRatio = 0.4f), label = "c")
                    Box(
                        Modifier.size(48.dp).scale(s).clip(CircleShape)
                            .border(if (sel) 4.dp else 0.dp, if (sel) C.Ink else Color.Transparent, CircleShape)
                            .padding(if (sel) 6.dp else 0.dp).clip(CircleShape).background(c)
                            .clickable(role = Role.RadioButton) { color = i },
                    )
                }
            }
            Gap(6.dp)
            Text(BeanNames[color], style = T.small)
        }
        Gap(32.dp)
        Candy(
            "Devam", {
                Store.name = name.trim(); Store.color = color; done()
            },
            Modifier.fillMaxWidth(), enabled = name.isNotBlank(),
            icon = Icons.AutoMirrored.Rounded.ArrowForward,
        )
    }
}

@Composable
private fun RoleStep(onRole: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
    ) {
        Gap(12.dp)
        Text("Bu telefon ne yapacak?", style = T.h1)
        Gap(6.dp)
        Text("İki telefona da İz'i kur. Biri haritada izler, diğeri konumunu paylaşır.", style = T.body.copy(color = C.Soft))
        Gap(24.dp)
        RoleCard(
            Icons.Rounded.Map, "Ben takip edeceğim",
            "Büyük haritada diğer telefonu canlı görürsün. Bir kod alırsın.",
            C.Gum, C.GumL,
        ) { onRole("admin") }
        Gap(16.dp)
        RoleCard(
            Icons.Rounded.MyLocation, "Konumumu paylaşacağım",
            "Diğer telefondaki kodu yazarsın. İstediğin an mola verebilirsin.",
            C.Mint, C.MintL,
        ) { onRole("share") }
        Gap(24.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bean(bean(Store.color), 44.dp, mood = BeanArt.LOOK)
            Spacer(Modifier.width(8.dp))
            Text("Merhaba ${Store.name}", style = T.small)
        }
    }
}

@Composable
private fun RoleCard(icon: ImageVector, title: String, text: String, color: Color, light: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().sticker().clickable(role = Role.Button, onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(60.dp).clip(RoundedCornerShape(20.dp)).background(light), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = color, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = T.h3)
            Gap(2.dp)
            Text(text, style = T.small)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(36.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}
