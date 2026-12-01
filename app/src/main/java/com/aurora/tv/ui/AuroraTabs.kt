package com.aurora.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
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

/** Barre du bas : loupe de recherche + catégories en pilules, au-dessus de la barre flottante. */
@Composable
fun AuroraCatBar(modifier: Modifier = Modifier, onSearch: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF008070D)))).padding(top = 18.dp, bottom = 92.dp, start = if (onSearch != null) 14.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onSearch != null) Box(
            Modifier.size(42.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(Brush.horizontalGradient(listOf(C.AuA, C.AuB))).clickable(onClick = onSearch),
            contentAlignment = Alignment.Center
        ) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Search, "Recherche", tint = Color(0xFF1A0A05), modifier = Modifier.size(24.dp)) }
        Box(Modifier.weight(1f)) { content() }
    }
}

private val gFmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE)

/** Guide TV Aurora : toutes les chaînes, ce qui passe maintenant et ensuite. */
@Composable
fun AuroraGuideScreen(m: AppModel, title: String) {
    val cats = m.visibleCats("live")
    val favs = run { m.store.version; m.store.favs(m.pid, "live") }
    var sel by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(if (favs.isNotEmpty()) "__fav" else "__all") }
    val vis = androidx.compose.runtime.remember(cats) { cats.map { it.id }.toSet() }
    val list by androidx.compose.runtime.produceState(initialValue = emptyList<com.aurora.tv.data.LiveStream>(), sel, m.live, favs, vis, m.liveSort) {
        val all = m.live; val s0 = sel; val f = favs; val v = vis; val mode = m.liveSort
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            m.sortLive(when (s0) { "__fav" -> all.filter { it.id in f }; "__all" -> all.filter { it.catId in v }; else -> all.filter { it.catId == s0 } }, mode)
        }
    }
    val epg = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<String, List<com.aurora.tv.data.EpgEntry>>() }
    var clock by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); clock = System.currentTimeMillis() } }
    Box(Modifier.fillMaxSize().background(Color(0xFF08070D))) {
        Column(Modifier.fillMaxSize()) {
            AuroraPageHeader(m, "Guide TV", sub = "${list.size} chaînes · maintenant et ensuite")
            if (list.isEmpty()) Empty("Aucune chaîne ici. Choisis « Tout » ou une catégorie en bas.")
            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), contentPadding = PaddingValues(top = 4.dp, bottom = 170.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.lazy.itemsIndexed(list, key = { _, s -> s.id }) { idx, s ->
                    androidx.compose.runtime.LaunchedEffect(s.id) {
                        if (!epg.containsKey(s.id)) epg[s.id] = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { try { m.client?.epgWindow(s) ?: emptyList() } catch (_: Exception) { emptyList() } }
                    }
                    val progs = epg[s.id]
                    val cur = progs?.firstOrNull { it.start <= clock && it.end > clock }
                    val nxt = progs?.filter { it.start >= (cur?.end ?: clock) }?.minByOrNull { it.start }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF16131F))
                            .clickable { m.go(com.aurora.tv.Screen.Player(com.aurora.tv.Playable.Live(list, idx))) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF241F31)), contentAlignment = Alignment.Center) {
                            Text(s.name.substringAfter("|").trim().take(2).uppercase(), color = AMuted, fontWeight = FontWeight.Bold)
                            if (s.icon.isNotBlank()) AsyncImage(model = s.icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(5.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(s.name.substringAfter("|").trim(), color = AMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                when { progs == null -> "…"; cur != null -> cur.title; else -> "En direct" },
                                color = APaper, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (cur != null) {
                                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))) {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(((clock - cur.start).toFloat() / (cur.end - cur.start).coerceAtLeast(1)).coerceIn(0f, 1f)).background(Brush.horizontalGradient(listOf(C.AuA, C.AuB))))
                                }
                                Text("${gFmt.format(java.util.Date(cur.start))} – ${gFmt.format(java.util.Date(cur.end))}" + (nxt?.let { "  ·  ensuite : ${it.title}" } ?: ""), color = AMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            } else if (nxt != null) Text("${gFmt.format(java.util.Date(nxt.start))} · ${nxt.title}", color = AMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        AuroraCatBar(Modifier.align(Alignment.BottomCenter), onSearch = { m.go(com.aurora.tv.Screen.Search) }) {
            androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip("★ Favoris", sel == "__fav") { sel = "__fav" } }
                item { Chip("Tout", sel == "__all") { sel = "__all" } }
                items(cats.size) { k -> val c = cats[k]; Chip(c.name, sel == c.id) { sel = c.id } }
            }
        }
    }
}
