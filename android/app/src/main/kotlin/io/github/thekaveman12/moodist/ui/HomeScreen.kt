package io.github.thekaveman12.moodist.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thekaveman12.moodist.AppContainer
import io.github.thekaveman12.moodist.R
import io.github.thekaveman12.moodist.data.MixState
import io.github.thekaveman12.moodist.data.MixStore
import io.github.thekaveman12.moodist.data.Sound
import io.github.thekaveman12.moodist.data.SoundCatalog
import io.github.thekaveman12.moodist.data.SoundCategory
import io.github.thekaveman12.moodist.data.SoundSetting
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

private const val VISIBLE_SOUNDS = 9
private const val FAVORITES = "favorites"

@Composable
fun HomeScreen(app: AppContainer, ui: UiState) {
    // These change with every step of a slider. They're read only in the smallest pieces that need them,
    // so moving one slider redraws one card and not the whole screen.
    val mix = app.mix.state.collectAsStateWithLifecycle()
    val loading = app.loadingSounds.collectAsStateWithLifecycle()
    val expanded by remember { app.settings.state.map { it.expandedCategories }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(remember { app.settings.value.expandedCategories })
    val grid = rememberLazyGridState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        merge(ui.messages, app.playback.messages).collectLatest {
            snackbar.showSnackbar(it, duration = SnackbarDuration.Short)
        }
    }

    val favorites by remember { derivedStateOf { mix.value.favorites } }
    val categories = remember(favorites) {
        if (favorites.isEmpty()) SoundCatalog.categories
        else listOf(
            SoundCategory(FAVORITES, "Favorites", R.drawable.ic_heart_filled, favorites.mapNotNull(SoundCatalog.byId::get)),
        ) + SoundCatalog.categories
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Mood.colors.background)) {
        val side = max(16.dp, (maxWidth - 808.dp) / 2)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 220.dp),
            state = grid,
            modifier = Modifier.fillMaxSize().testTag("sounds"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = side, end = side, bottom = 110.dp),
        ) {
            item("hero", { GridItemSpan(maxLineSpan) }, "hero") { Hero(side) }
            item("controls", { GridItemSpan(maxLineSpan) }, "controls") {
                val playing by remember { derivedStateOf { mix.value.playing } }
                val hasSelection by remember { derivedStateOf { mix.value.hasSelection } }
                val canUndo by remember { derivedStateOf { mix.value.undo != null } }
                MixControls(
                    playing = playing,
                    hasSelection = hasSelection,
                    canUndo = canUndo,
                    onToggle = { ui.togglePlay(app.mix) },
                    onSave = { ui.open(SheetKind.Presets) },
                    onClear = app.mix::clear,
                    onUndo = app.mix::restore,
                    onSearch = { ui.open(SheetKind.Search) },
                )
            }
            for (category in categories) {
                category(
                    category = category,
                    expanded = category.id in expanded,
                    mix = mix,
                    loading = loading,
                    app = app,
                )
            }
        }

        val heroVisible by remember { derivedStateOf { grid.firstVisibleItemIndex == 0 && !grid.isScrolledPastHero() } }
        LaunchedEffect(heroVisible) { ui.heroVisible = heroVisible }
        if (!heroVisible) {
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Mood.colors.background.copy(alpha = 0.92f)))
        }

        val scrolled by remember { derivedStateOf { grid.firstVisibleItemIndex > 1 } }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(scrolled) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RoundButton(R.drawable.ic_arrow_up, "Scroll to top") { scope.launch { grid.animateScrollToItem(0) } }
                    val playing by remember { derivedStateOf { mix.value.playing } }
                    RoundButton(
                        if (playing) R.drawable.ic_pause else R.drawable.ic_play,
                        if (playing) "Pause mix" else "Play mix",
                    ) { ui.togglePlay(app.mix) }
                }
            }
            Spacer(Modifier.weight(1f))
            PillButton(R.drawable.ic_playlist, "Play a mix") { ui.open(SheetKind.Mixes) }
            AppMenu(app, ui)
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp)) {
            Snackbar(it, containerColor = Mood.colors.inverted, contentColor = Mood.colors.onInverted)
        }
    }

    Sheets(app, ui)
}

/** By then the image has mostly faded into the page. */
private fun LazyGridState.isScrolledPastHero(): Boolean {
    val hero = layoutInfo.visibleItemsInfo.firstOrNull() ?: return false
    return firstVisibleItemScrollOffset > hero.size.height * 0.6f
}

private fun LazyGridScope.category(
    category: SoundCategory,
    expanded: Boolean,
    mix: State<MixState>,
    loading: State<Set<String>>,
    app: AppContainer,
) {
    val id = category.id
    item("$id-title", { GridItemSpan(maxLineSpan) }, "title") { CategoryTitle(category) }
    val visible = if (expanded) category.sounds else category.sounds.take(VISIBLE_SOUNDS)
    items(visible, { "$id/${it.id}" }, contentType = { "sound" }) { sound ->
        val setting by remember(sound.id) { derivedStateOf { mix.value[sound.id] } }
        val isLoading by remember(sound.id) { derivedStateOf { sound.id in loading.value } }
        SoundCard(sound, setting, isLoading, app.mix, Modifier.animateItem())
    }
    if (category.sounds.size > VISIBLE_SOUNDS) {
        item("$id-more", { GridItemSpan(maxLineSpan) }, "more") {
            val hiddenSelection by remember(category, expanded) {
                derivedStateOf { !expanded && category.sounds.drop(VISIBLE_SOUNDS).any { mix.value[it.id].selected } }
            }
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), Alignment.Center) {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Mood.colors.surface)
                        .border(1.dp, Mood.colors.borderStrong, CircleShape)
                        .clickable {
                            app.settings.update {
                                it.copy(expandedCategories = if (expanded) it.expandedCategories - id else it.expandedCategories + id)
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(if (expanded) "Show less" else "Show more", color = Mood.colors.subtle, style = Mood.small)
                    if (hiddenSelection) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .background(Mood.colors.inverted, CircleShape)
                                .semantics { contentDescription = "Hidden sounds are selected" },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(side: Dp) {
    val background = Mood.colors.background
    Box(Modifier.bleed(side).fillMaxWidth().height(400.dp)) {
        Image(
            painterResource(R.drawable.hero),
            null,
            Modifier.fillMaxSize().drawWithCache {
                val shade = Brush.verticalGradient(
                    0f to Color(0x8509090B),
                    0.55f to Color(0x8509090B),
                    0.78f to background.copy(alpha = 0.6f),
                    1f to background,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(shade)
                }
            },
            contentScale = ContentScale.Crop,
        )
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(top = 44.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MoodIcon(R.drawable.ic_logo, null, size = 44.dp, tint = Color.White.copy(alpha = 0.9f))
            Text(
                "Ambient Sounds\nFor Focus and Calm",
                Modifier.padding(top = 22.dp).semantics { heading() },
                color = Color.White,
                style = Mood.display.copy(fontSize = 36.sp, lineHeight = 38.sp),
                textAlign = TextAlign.Center,
            )
            Row(
                Modifier
                    .padding(top = 20.dp)
                    .background(Color(0x5209090B), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MoodIcon(R.drawable.ic_soundwave, null, size = 14.dp, tint = Color.White)
                Text("${SoundCatalog.sounds.size} ambient sounds", color = Color.White.copy(alpha = 0.85f), style = Mood.small)
            }
        }
    }
}

/** Widens an item past the grid's side padding, to the edges of the screen. */
private fun Modifier.bleed(side: Dp) = layout { measurable, constraints ->
    val extra = side.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = extra * 2))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
private fun MixControls(
    playing: Boolean,
    hasSelection: Boolean,
    canUndo: Boolean,
    onToggle: () -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onUndo: () -> Unit,
    onSearch: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(R.drawable.ic_search, "Search sounds", onClick = onSearch)
        PillButton(
            if (playing) R.drawable.ic_pause else R.drawable.ic_play,
            if (playing) "Pause" else "Play",
            Modifier.widthIn(min = 120.dp),
            onToggle,
        )
        AnimatedVisibility(hasSelection) { RoundButton(R.drawable.ic_save, "Save current mix", onClick = onSave) }
        AnimatedVisibility(hasSelection || canUndo) {
            if (canUndo) RoundButton(R.drawable.ic_undo, "Restore previous sounds", onClick = onUndo)
            else RoundButton(R.drawable.ic_trash, "Unselect all sounds", onClick = onClear)
        }
    }
}

@Composable
private fun CategoryTitle(category: SoundCategory) {
    val line = Mood.colors.borderStrong
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(1.dp).height(60.dp).background(Brush.verticalGradient(listOf(Color.Transparent, line))))
        Box(
            Modifier.size(45.dp).background(Mood.colors.surface, CircleShape).border(1.dp, line, CircleShape),
            contentAlignment = Alignment.Center,
        ) { MoodIcon(category.icon, null) }
        Text(category.title, Modifier.padding(top = 12.dp).semantics { heading() }, color = Mood.colors.foreground, style = Mood.categoryTitle)
    }
}

@Composable
private fun SoundCard(sound: Sound, setting: SoundSetting, loading: Boolean, mix: MixStore, modifier: Modifier = Modifier) {
    val colors = Mood.colors
    val selected = setting.selected
    val background by animateColorAsState(if (selected) colors.surface else colors.background, label = "card")
    Row(
        modifier
            .fillMaxWidth()
            .height(96.dp)
            .background(background)
            .border(1.dp, if (selected) colors.selectedBorder else colors.border)
            .clickable { mix.toggle(sound.id) }
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = "${sound.label} sound"
            }
            .testTag("sound-${sound.id}"),
    ) {
        Box(
            Modifier
                .width(52.dp)
                .fillMaxHeight()
                .then(if (selected) Modifier.background(colors.inverted) else Modifier.stripes(colors.border)),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(20.dp), if (selected) colors.onInverted else colors.subtle, 2.dp)
            else MoodIcon(sound.icon, null, tint = if (selected) colors.onInverted else colors.subtler)
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 14.dp, end = 4.dp), Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sound.label,
                    Modifier.weight(1f),
                    color = colors.foreground,
                    style = Mood.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                SmallIconButton(
                    if (setting.favorite) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                    if (setting.favorite) "Remove ${sound.label} from favorites" else "Add ${sound.label} to favorites",
                    { mix.toggleFavorite(sound.id) },
                    Modifier.height(40.dp),
                    tint = if (setting.favorite) colors.foreground else colors.subtler,
                )
            }
            Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                ThinSlider(
                    setting.volume,
                    { mix.setVolume(sound.id, it) },
                    "${sound.label} volume",
                    Modifier.weight(1f).height(40.dp),
                    enabled = selected,
                )
                if (selected) SwellButton(sound, setting.swelling) { mix.toggleSwell(sound.id) }
            }
        }
    }
}

@Composable
private fun SwellButton(sound: Sound, on: Boolean, onClick: () -> Unit) {
    val colors = Mood.colors
    val tint = if (on) colors.foreground else colors.subtle
    Row(
        Modifier
            .padding(start = 8.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (on) colors.surfaceActive else Color.Transparent)
            .clickable(onClickLabel = "Gently raise and lower the volume", role = Role.Switch, onClick = onClick)
            .semantics {
                selected = on
                contentDescription = "Swell ${sound.label}"
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MoodIcon(R.drawable.ic_swell, null, size = 15.dp, tint = tint)
        Text("Swell", color = tint, style = Mood.small)
    }
}

/** The diagonal lines behind the icon of an unselected sound. */
private fun Modifier.stripes(color: Color) = drawWithCache {
    val gap = 6.dp.toPx() * 1.414f
    val stroke = 1.dp.toPx()
    val (width, height) = size
    val points = buildList {
        var x = 0f
        while (x < width + height) {
            // Cut to the card's edge here, so that drawing needs no clipping.
            val top = if (x > width) x - width else 0f
            val bottom = if (x < height) x else height
            add(Offset(x - top, top))
            add(Offset(x - bottom, bottom))
            x += gap
        }
    }
    onDrawBehind {
        drawPoints(points, PointMode.Lines, color, stroke)
        drawLine(color, Offset(size.width, 0f), Offset(size.width, size.height), stroke)
    }
}

@Composable
fun RoundButton(icon: Int, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Mood.colors.surface)
            .border(BorderStroke(1.dp, Mood.colors.borderStrong), CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { MoodIcon(icon, description) }
}

@Composable
fun PillButton(icon: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(Mood.colors.inverted)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MoodIcon(icon, null, tint = Mood.colors.onInverted)
        Text(label, color = Mood.colors.onInverted, style = Mood.label)
    }
}
