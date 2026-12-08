@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.aurora.tv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.tv.AppModel
import com.aurora.tv.Screen
import com.aurora.tv.data.LiveStream
import com.aurora.tv.data.Series
import com.aurora.tv.data.Vod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF08070D)
private val Paper = Color(0xFFF5F2EC)
private val Muted = Color(0xFFA7A4B5)
private val Surface = Color(0xFF16131F)

private fun accent() = Brush.horizontalGradient(listOf(C.AuA, C.AuB))

/** Couleur dominante d'une affiche, ramenée à une teinte lumineuse mais pas blanche (pour la lueur du fond). */
private fun glowOf(d: android.graphics.drawable.Drawable?): Color? {
    val bmp = (d as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return null
    return try {
        val soft = bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return null
        val small = android.graphics.Bitmap.createScaledBitmap(soft, 48, 72, true)
        val p = androidx.palette.graphics.Palette.from(small).generate()
        val base = p.getVibrantColor(p.getDominantColor(0xFF5B21D6.toInt()))
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(base, hsv)
        hsv[1] = hsv[1].coerceIn(0.45f, 1f)
        hsv[2] = hsv[2].coerceIn(0.5f, 0.9f)
        Color(android.graphics.Color.HSVToColor(hsv))
    } catch (_: Throwable) { null }
}

@Composable
private fun AuroraExplorer(m: AppModel) {
    if (m.loading && m.vods.isEmpty() && m.series.isEmpty()) { Loading("Chargement du catalogue…"); return }
    if (m.loadError != null && m.vods.isEmpty()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(m.loadError ?: "", color = C.Sub)
            Spacer(Modifier.height(16.dp))
            LumoButton("Réessayer") { m.loadCatalog(true) }
        }
        return
    }
    val vodOk = m.allowedCatIds("vod")
    val serOk = m.allowedCatIds("series")
    val hd by produceState(initialValue = homeCache?.takeIf { it.src === m.vods && it.srcSer === m.series && it.vodOk == vodOk && it.serOk == serOk }, m.vods, m.series, vodOk, serOk, m.vodCats) {
        val srcV = m.vods; val srcS = m.series; val cats = m.vodCats
        if (value?.let { it.src === srcV && it.srcSer === srcS && it.vodOk == vodOk && it.serOk == serOk } == true) return@produceState
        value = withContext(Dispatchers.Default) { buildHome(m, srcV, srcS, cats, vodOk, serOk) }.also { homeCache = it }
    }
    val h = hd ?: run { Loading("Chargement…"); return }
    val vods = h.vods
    val vodsById = h.vodsById
    val seriesById = h.seriesById

    val progress = m.progressList().filter { !it.finished }
        .filter { p -> if (m.vods.isEmpty()) true else if (p.kind == "ep") p.parentId in seriesById else p.itemId in vodsById }
        .distinctBy { (if (it.kind == "ep") "s" else "v") + m.filmKey(it.title).substringBefore("|").ifBlank { it.parentId + it.itemId } }
        .take(30)
    val favVod = run { m.store.version; m.store.favs(m.pid, "vod") }
    val favSer = run { m.store.version; m.store.favs(m.pid, "series") }
    val myList: List<Any> = favVod.mapNotNull { vodsById[it] } + favSer.mapNotNull { seriesById[it] }

    val liveOk = m.allowedCatIds("live")
    val favLive = run { m.store.version; m.store.favs(m.pid, "live") }
    val channels = remember(m.live, favLive, liveOk) {
        val fav = m.live.filter { it.id in favLive && it.catId in liveOk }
        if (fav.isNotEmpty()) m.sortLive(fav, m.liveSort) else m.live.filter { it.catId in liveOk && it.icon.isNotBlank() }.take(12)
    }

    val heroList = remember(h.recentVods) { h.recentVods.filter { it.icon.isNotBlank() }.ifEmpty { h.recentVods }.take(8) }

    val tmdbKey = com.aurora.tv.data.TmdbArt.key
    val top10 by produceState(initialValue = emptyList<Vod>(), vods, tmdbKey) {
        if (tmdbKey.isBlank() || vods.isEmpty()) return@produceState
        kotlinx.coroutines.delay(2500)
        val trending = withContext(Dispatchers.IO) { com.aurora.tv.data.TmdbArt.trendingTitles() }
        value = m.matchTitles(trending).filter { it.catId in vodOk }.take(10)
    }
    val lastFilm = progress.firstOrNull { it.kind == "vod" }
    val recos by produceState(initialValue = "" to emptyList<Vod>(), lastFilm?.title, vods, tmdbKey) {
        val t = lastFilm?.title ?: return@produceState
        if (tmdbKey.isBlank() || vods.isEmpty()) return@produceState
        kotlinx.coroutines.delay(4000)
        val titles = withContext(Dispatchers.IO) { com.aurora.tv.data.TmdbArt.recommendTitles(t) }
        val found = m.matchTitles(titles).filter { it.catId in vodOk && m.filmKey(it.name) != m.filmKey(t) }.take(20)
        value = com.aurora.tv.data.TmdbArt.split(t).first to found
    }

    val pager = rememberPagerState(pageCount = { heroList.size.coerceAtLeast(1) })
    val ambient = remember { mutableStateMapOf<Int, Color>() }
    val glow by animateColorAsState(ambient[pager.currentPage] ?: Color(0xFF5B21D6), tween(700), label = "glow")

    Box(Modifier.fillMaxSize().background(Ink)) {
        // Lueur : la couleur de l'affiche en cours déborde sur toute la page
        Box(Modifier.fillMaxWidth().height(640.dp).background(Brush.verticalGradient(listOf(glow.copy(alpha = 0.60f), glow.copy(alpha = 0.22f), Color.Transparent))))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
            item(key = "hdr") { AuroraHeader(m) }
            if (heroList.isNotEmpty()) {
                item(key = "pager") {
                    HorizontalPager(
                        state = pager, contentPadding = PaddingValues(horizontal = 52.dp), pageSpacing = 14.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val v = heroList[page]
                        HeroPoster(m, v, page, pager, ambient)
                    }
                }
                item(key = "info") {
                    val v = heroList.getOrNull(pager.currentPage) ?: heroList.first()
                    HeroInfo(m, v, heroList.size, pager.currentPage)
                }
            }
            if (progress.isNotEmpty()) {
                item(key = "resume") {
                    SectionHead("Reprendre", null)
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(progress, key = { it.key }) { p -> AuroraProgressCard(m, p, vodsById, seriesById, onAskRemove = { }) }
                    }
                }
            }
            if (top10.isNotEmpty()) {
                item(key = "top10") {
                    SectionHead("Top 10 de la semaine", null)
                    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(top10.size) { i -> TopTenItem(m, i + 1, top10[i]) }
                    }
                }
            }
            if (channels.isNotEmpty()) {
                item(key = "live") {
                    SectionHead("En direct maintenant", "LIVE")
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(channels, key = { "ch" + it.id }) { c -> LiveCard(m, c, channels) }
                    }
                }
            }
            if (myList.isNotEmpty()) {
                item(key = "mylist") {
                    SectionHead("Ma liste", null)
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(myList.size) { i ->
                            when (val x = myList[i]) {
                                is Vod -> AuroraPoster(x.name, x.icon, "movie", 118.dp) { m.go(Screen.MovieDetail(x)) }
                                is Series -> AuroraPoster(x.name, x.cover, "tv", 118.dp) { m.go(Screen.SeriesDetail(x)) }
                            }
                        }
                    }
                }
            }
            if (recos.second.isNotEmpty()) {
                item(key = "recos") {
                    SectionHead("Parce que tu as regardé ${recos.first}", null)
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(recos.second, key = { "rc" + it.id }) { v -> AuroraPoster(v.name, v.icon, "movie", 118.dp) { m.go(Screen.MovieDetail(v)) } }
                    }
                }
            }
            if (h.recentVods.isNotEmpty()) {
                item(key = "newfilms") {
                    SectionHead("Nouveautés", null)
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(h.recentVods, key = { "nv" + it.id }) { v -> AuroraPoster(v.name, v.icon, "movie", 118.dp) { m.go(Screen.MovieDetail(v)) } }
                    }
                }
            }
            if (h.recentSeries.isNotEmpty()) {
                item(key = "newseries") {
                    SectionHead("Séries à suivre", null)
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(h.recentSeries, key = { "ns" + it.id }) { s -> AuroraPoster(s.name, s.cover, "tv", 118.dp) { m.go(Screen.SeriesDetail(s)) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuroraHeader(m: AppModel) {
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val hello = if (hour >= 18 || hour < 5) "Bonsoir" else "Bonjour"
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(hello, color = Muted, fontSize = 14.sp)
            Text(m.profile?.name ?: "Aurora", color = Paper, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DownloadsShortcut(m)
        Spacer(Modifier.width(8.dp))
        GlassIcon(Icons.Default.Search, "Rechercher") { m.go(Screen.Search) }
        Spacer(Modifier.width(8.dp))
        GlassIcon(Icons.Default.Settings, "Réglages") { m.tab = com.aurora.tv.Tab.Settings }
        Spacer(Modifier.width(8.dp))
        m.profile?.let { p -> Box(Modifier.clickable(onClickLabel = "Changer de profil") { m.openProfiles() }) { ProfileAvatar(p.name, p.color, p.photo, 44.dp) } }
    }
}

@Composable
private fun GlassIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x2EFFFFFF), CircleShape).clickable(onClickLabel = desc, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = desc, tint = Paper, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun HeroPoster(m: AppModel, v: Vod, page: Int, pager: androidx.compose.foundation.pager.PagerState, ambient: MutableMap<Int, Color>) {
    val art = rememberTmdbArt("movie", v.name)
    val img = art?.poster?.ifBlank { null } ?: v.icon
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxWidth().aspectRatio(2f / 3f)
            .graphicsLayer {
                val off = Math.abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceAtMost(1f)
                val s = 1f - 0.10f * off
                scaleX = s; scaleY = s; alpha = 1f - 0.5f * off
            }
            .clip(RoundedCornerShape(30.dp)).background(Surface)
            .clickable { m.go(Screen.MovieDetail(v)) }
    ) {
        Text(v.name, color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(16.dp))
        if (img.isNotBlank()) AsyncImage(
            model = img, contentDescription = v.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            onSuccess = { st ->
                if (!ambient.containsKey(page)) {
                    val d = st.result.drawable
                    scope.launch(Dispatchers.Default) { glowOf(d)?.let { ambient[page] = it } }
                }
            }
        )
        val rating = v.rating.toDoubleOrNull()?.takeIf { it > 0 }
        if (rating != null) Row(
            Modifier.align(Alignment.TopEnd).padding(12.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(6.dp).background(C.AuB, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text("%.1f".format(rating), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun HeroInfo(m: AppModel, v: Vod, count: Int, current: Int) {
    val (title, year) = com.aurora.tv.data.TmdbArt.split(v.name)
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title.ifBlank { v.name }, color = Paper, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp, lineHeight = 32.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull("Film", year.ifBlank { null }).joinToString("  ·  "), color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(50)).background(accent())
                    .clickable { m.go(Screen.Player(com.aurora.tv.Playable.Movie(v))) },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.PlayArrow, null, tint = Color(0xFF1A0A05), modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(6.dp))
                Text("Lecture", color = Color(0xFF1A0A05), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            val fav = m.isFav("vod", v.id)
            Box(
                Modifier.size(54.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x38FFFFFF), CircleShape)
                    .clickable(onClickLabel = if (fav) "Retirer de Ma liste" else "Ajouter à Ma liste") { m.toggleFav("vod", v.id) },
                contentAlignment = Alignment.Center
            ) { Text(if (fav) "✓" else "+", color = Paper, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            Box(
                Modifier.size(54.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x38FFFFFF), CircleShape)
                    .clickable(onClickLabel = "Plus d'infos") { m.go(Screen.MovieDetail(v)) },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Info, contentDescription = "Plus d'infos", tint = Paper, modifier = Modifier.size(24.dp)) }
        }
        if (count > 1) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(count) { i ->
                Box(Modifier.height(6.dp).width(if (i == current) 22.dp else 6.dp).clip(CircleShape).background(if (i == current) Paper else Color(0x55FFFFFF)))
            }
        }
    }
}

@Composable
private fun SectionHead(title: String, tag: String?) {
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Paper, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (tag != null) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(7.dp).background(C.AuA, CircleShape))
            Spacer(Modifier.width(5.dp))
            Text(tag, color = Color(0xFFFF8A6B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TopTenItem(m: AppModel, rank: Int, v: Vod) {
    val w = if (rank >= 10) 214.dp else 176.dp
    Box(Modifier.width(w).height(196.dp).clickable { m.go(Screen.MovieDetail(v)) }) {
        Text(
            "$rank", modifier = Modifier.align(Alignment.BottomStart).offset(x = (-2).dp, y = 24.dp),
            style = TextStyle(fontSize = 172.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-12).sp, color = Color(0x73FFFFFF), drawStyle = Stroke(width = 4f))
        )
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 4.dp)) {
            AuroraPoster(v.name, v.icon, "movie", 112.dp) { m.go(Screen.MovieDetail(v)) }
        }
    }
}

@Composable
private fun LiveCard(m: AppModel, c: LiveStream, list: List<LiveStream>) {
    LaunchedEffect(c.id) { m.loadNow(c.id) }
    val hue = remember(c.name) { (Math.abs(c.name.hashCode()) % 360).toFloat() }
    val top = remember(hue) { Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.65f, 0.55f))) }
    val bottom = remember(hue) { Color(android.graphics.Color.HSVToColor(floatArrayOf((hue + 40f) % 360f, 0.7f, 0.25f))) }
    Box(
        Modifier.width(196.dp).height(116.dp).clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(top, bottom)))
            .clickable { m.go(Screen.Player(com.aurora.tv.Playable.Live(list, list.indexOf(c).coerceAtLeast(0)))) }
    ) {
        if (c.icon.isNotBlank()) AsyncImage(model = c.icon, contentDescription = c.name, contentScale = ContentScale.Fit, modifier = Modifier.align(Alignment.TopStart).padding(12.dp).size(38.dp))
        Row(
            Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(Color(0xFFFF3B30)).padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) { Text("EN DIRECT", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xB3000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
            Text(m.nowPlaying[c.id]?.ifBlank { null } ?: c.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(c.name, color = Color(0xD9FFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AuroraPoster(title: String, image: String, kind: String, width: Dp, onClick: () -> Unit) {
    val art = rememberTmdbArt(kind, title)
    val providerImg = image
    var tmdbFailed by remember(title) { mutableStateOf(false) }
    val img = (if (tmdbFailed) null else art?.poster?.ifBlank { null }) ?: providerImg
    Box(Modifier.width(width).aspectRatio(2f / 3f).clip(RoundedCornerShape(18.dp)).background(Surface).clickable(onClick = onClick)) {
        Text(title, color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center).padding(8.dp))
        if (img.isNotBlank()) AsyncImage(
            model = img, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            onError = { if (img != providerImg) tmdbFailed = true }
        )
    }
}


// =====================================================================================
// Accueil « Immersion » : une affiche en plein écran, on glisse vers le haut pour la suivante
// =====================================================================================

@Composable
fun AuroraHome(m: AppModel) {
    var mode by rememberSaveable { mutableStateOf(0) }
    Box(Modifier.fillMaxSize().background(Ink)) {
        if (mode == 0) ImmersiveHome(m) else Box(Modifier.fillMaxSize().padding(top = 58.dp)) { AuroraExplorer(m) }
        TopTabs(m, mode) { mode = it }
    }
}

@Composable
private fun TopTabs(m: AppModel, mode: Int, onMode: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TabWord("Pour toi", mode == 0) { onMode(0) }
            TabWord("Explorer", mode == 1) { onMode(1) }
            TabWord("Films", false) { m.tab = com.aurora.tv.Tab.Movies }
            TabWord("Séries", false) { m.tab = com.aurora.tv.Tab.Series }
        }
        if (mode == 0) { DownloadsShortcut(m); Spacer(Modifier.width(8.dp)); GlassIcon(Icons.Default.Search, "Rechercher") { m.go(Screen.Search) } }
    }
}

@Composable
private fun TabWord(label: String, on: Boolean, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(label, color = if (on) Paper else Color(0xFFD5D1E0), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.height(3.dp).width(if (on) 26.dp else 0.dp).clip(RoundedCornerShape(2.dp)).background(accent()))
    }
}

@Composable
private fun ImmersiveHome(m: AppModel) {
    if (m.loading && m.vods.isEmpty() && m.series.isEmpty()) { Loading("Chargement du catalogue…"); return }
    if (m.loadError != null && m.vods.isEmpty()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(m.loadError ?: "", color = C.Sub)
            Spacer(Modifier.height(16.dp))
            LumoButton("Réessayer") { m.loadCatalog(true) }
        }
        return
    }
    val vodOk = m.allowedCatIds("vod")
    val serOk = m.allowedCatIds("series")
    val hd by produceState(initialValue = homeCache?.takeIf { it.src === m.vods && it.srcSer === m.series && it.vodOk == vodOk && it.serOk == serOk }, m.vods, m.series, vodOk, serOk, m.vodCats) {
        val srcV = m.vods; val srcS = m.series; val cats = m.vodCats
        if (value?.let { it.src === srcV && it.srcSer === srcS && it.vodOk == vodOk && it.serOk == serOk } == true) return@produceState
        value = withContext(Dispatchers.Default) { buildHome(m, srcV, srcS, cats, vodOk, serOk) }.also { homeCache = it }
    }
    val h = hd ?: run { Loading("Chargement…"); return }
    val tmdbKey = com.aurora.tv.data.TmdbArt.key
    val top10 by produceState(initialValue = emptyList<Vod>(), h.vods, tmdbKey) {
        if (tmdbKey.isBlank() || h.vods.isEmpty()) return@produceState
        val trending = withContext(Dispatchers.IO) { com.aurora.tv.data.TmdbArt.trendingTitles() }
        value = m.matchTitles(trending).filter { it.catId in vodOk }.take(10)
    }
    val pages = remember(h.recentVods, top10) {
        (top10 + h.recentVods).distinctBy { it.id }.filter { it.icon.isNotBlank() }.ifEmpty { h.recentVods }.take(14)
    }
    if (pages.isEmpty()) { Loading("Aucun film pour l'instant"); return }
    val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { pages.size })
    Box(Modifier.fillMaxSize()) {
        VerticalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val v = pages[page]
            ImmersivePage(m, v, top10.indexOfFirst { it.id == v.id })
        }
        // Repères : quelle affiche parmi les autres
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, top = 60.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            pages.forEachIndexed { i, _ ->
                val on = i == pager.currentPage
                Box(Modifier.width(4.dp).height(if (on) 34.dp else 12.dp).clip(RoundedCornerShape(2.dp)).background(if (on) accent() else Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x66FFFFFF)))))
            }
        }
        if (pager.currentPage < pages.size - 1) Text(
            "Glisse vers le haut pour le film suivant", color = Color(0xFFC9C5D6), fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 88.dp)
        )
    }
}

@Composable
private fun ImmersivePage(m: AppModel, v: Vod, rank: Int) {
    val art = rememberTmdbArt("movie", v.name)
    val img = art?.poster?.ifBlank { null } ?: v.icon
    var info by remember(v.id) { mutableStateOf<com.aurora.tv.data.VodInfo?>(null) }
    LaunchedEffect(v.id) {
        info = withContext(Dispatchers.IO) { try { m.client?.vodInfo(v.id) } catch (_: Exception) { null } }
    }
    val plot by produceState("", v.id, info) {
        value = info?.plot?.trim().orEmpty().ifBlank { withContext(Dispatchers.IO) { com.aurora.tv.data.TmdbArt.overview("movie", v.name) } }
    }
    val (rawTitle, rawYear) = com.aurora.tv.data.TmdbArt.split(v.name)
    val title = rawTitle.ifBlank { v.name }.uppercase()
    val genre = info?.genre?.ifBlank { null }?.split(",")?.firstOrNull()?.trim()
    val chip = listOfNotNull(if (rank >= 0) "N°${rank + 1} DU TOP 10" else "À LA UNE", genre?.uppercase()).joinToString(" · ")
    val meta = listOfNotNull(
        info?.year?.ifBlank { null } ?: rawYear.ifBlank { null },
        prettyDuration(info?.duration),
        v.rating.toDoubleOrNull()?.takeIf { it > 0 }?.let { "★ %.1f".format(it) }
    ).joinToString("  ·  ")
    val titleSize = when { title.length > 22 -> 34.sp; title.length > 14 -> 44.sp; title.length > 9 -> 56.sp; else -> 72.sp }

    Box(Modifier.fillMaxSize().background(Ink).clickable { m.go(Screen.MovieDetail(v)) }) {
        if (img.isNotBlank()) AsyncImage(model = img, contentDescription = v.name, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xB307060D), 0.2f to Color.Transparent, 0.42f to Color.Transparent, 0.8f to Color(0xEB07060D), 1f to Ink)))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 22.dp, end = 58.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                chip, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x24FFFFFF)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Text(title, color = Paper, fontSize = titleSize, fontWeight = FontWeight.ExtraBold, letterSpacing = (-2.5).sp, lineHeight = titleSize * 0.92f, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (meta.isNotBlank()) Text(meta, color = Color(0xFFD5D1E0), fontSize = 14.sp)
            if (plot.isNotBlank()) Text(plot, color = Color(0xFFE4E0EE), fontSize = 15.sp, lineHeight = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(50)).background(accent())
                        .clickable { m.go(Screen.Player(com.aurora.tv.Playable.Movie(v))) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PlayArrow, null, tint = Color(0xFF1A0A05), modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lecture", color = Color(0xFF1A0A05), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                val fav = m.isFav("vod", v.id)
                Box(
                    Modifier.size(54.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x40FFFFFF), CircleShape)
                        .clickable(onClickLabel = if (fav) "Retirer de Ma liste" else "Ajouter à Ma liste") { m.toggleFav("vod", v.id) },
                    contentAlignment = Alignment.Center
                ) { Text(if (fav) "✓" else "+", color = Paper, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Barre du bas flottante en verre (accueil Immersion) : Accueil, Direct, Ma liste, Réglages, Profil. */
@Composable
fun AuroraDock(m: AppModel, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(horizontal = 36.dp, vertical = 18.dp).fillMaxWidth().height(60.dp).clip(RoundedCornerShape(50))
            .background(Color(0xB8161322)).border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(50)),
        horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically
    ) {
        DockIcon(Icons.Default.Home, "Accueil", m.tab == com.aurora.tv.Tab.Home) { m.tab = com.aurora.tv.Tab.Home }
        DockIcon(Icons.Default.PlayArrow, "Direct", m.tab == com.aurora.tv.Tab.Live) { m.tab = com.aurora.tv.Tab.Live }
        DockIcon(Icons.Default.Menu, "Films et séries", m.tab == com.aurora.tv.Tab.Movies || m.tab == com.aurora.tv.Tab.Series) { m.tab = com.aurora.tv.Tab.Movies }
        DockIcon(Icons.Default.Search, "Recherche", false) { m.go(Screen.Search) }
        DockIcon(Icons.Default.Favorite, "Ma liste", m.tab == com.aurora.tv.Tab.MyList) { m.tab = com.aurora.tv.Tab.MyList }
        DockIcon(Icons.Default.Settings, "Réglages", m.tab == com.aurora.tv.Tab.Settings) { m.tab = com.aurora.tv.Tab.Settings }
    }
}

@Composable
private fun DockIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).clickable(onClickLabel = desc, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = desc, tint = if (on) C.AuB else Color(0xFFC9C5D6), modifier = Modifier.size(26.dp))
    }
}
