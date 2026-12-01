package com.aurora.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.tv.AppModel
import com.aurora.tv.Tab

private val APaper = Color(0xFFF5F2EC)
private val AMuted = Color(0xFFA7A4B5)

/** En-tête commun des onglets Aurora : gros titre, sous-titre, interrupteur Films/Séries optionnel. */
@Composable
fun AuroraPageHeader(m: AppModel, title: String, sub: String? = null, browse: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = APaper, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
                if (!sub.isNullOrBlank()) Text(sub, color = AMuted, fontSize = 13.sp)
            }
            trailing?.invoke()
        }
        if (browse) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0x1FFFFFFF)).padding(3.dp)) {
                listOf(Tab.Movies to "Films", Tab.Series to "Séries").forEach { (t, l) ->
                    val on = m.tab == t
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (on) Brush.horizontalGradient(listOf(C.AuA, C.AuB)) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                            .clickable { m.tab = t }.padding(horizontal = 24.dp, vertical = 8.dp)
                    ) { Text(l, color = if (on) Color(0xFF1A0A05) else APaper, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                }
            }
        }
    }
}

/** Grande carte « À la une » en tête des Films/Séries. */
@Composable
fun AuroraFeatured(title: String, image: String, kind: String, rating: String, onClick: () -> Unit) {
    val art = rememberTmdbArt(kind, title)
    val img = art?.backdrop?.ifBlank { null } ?: image
    val clean = com.aurora.tv.data.TmdbArt.split(title).first.ifBlank { title }
    Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF16131F)).clickable(onClick = onClick)) {
        if (img.isNotBlank()) AsyncImage(model = img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color(0xEE08070D))))
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(C.AuA, C.AuB))).padding(horizontal = 10.dp, vertical = 3.dp)) {
                Text("À LA UNE", color = Color(0xFF1A0A05), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            }
            Text(clean.uppercase(), color = APaper, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            rating.toDoubleOrNull()?.takeIf { it > 0 }?.let { Text("★ %.1f".format(it), color = C.AuB, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Barre de catégories en bas (au-dessus de la barre flottante), pour atteindre les pilules au pouce. */
@Composable
fun AuroraCatBar(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF008070D)))).padding(top = 18.dp, bottom = 92.dp)) { content() }
}
