package io.groovin.vivid.sample

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.groovin.vivid.BackgroundEffectStatus
import io.groovin.vivid.BackgroundSource
import io.groovin.vivid.backgroundSource
import io.groovin.vivid.rememberBackgroundSource
import org.jetbrains.compose.resources.painterResource

/**
 * Shared demo used by the Android, Desktop, iOS and Web sample apps.
 *
 * @param onDarkStyleChanged lets the host match system bar icons to the applied style.
 */
@Composable
fun SampleApp(onDarkStyleChanged: (Boolean) -> Unit = {}) {
    var style by remember { mutableStateOf(GalleryStyles.first()) }
    LaunchedEffect(style) { onDarkStyleChanged(style.isDark) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var barStatus by remember { mutableStateOf<BackgroundEffectStatus?>(null) }
    // The dialog fades in; on iOS / Desktop / Web a backdrop under a translucent parent needs a source.
    val source = rememberBackgroundSource()

    val statusBar = WindowInsets.statusBars.asPaddingValues()
    val navigationBar = WindowInsets.navigationBars.asPaddingValues()

    Box(Modifier.fillMaxSize().background(style.page)) {
        Gallery(
            source = source,
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = statusBar.calculateTopPadding() + AppBarHeight + 24.dp,
                bottom = navigationBar.calculateBottomPadding() + TabBarHeight + 28.dp,
            ),
        )

        style.edges?.let { edges ->
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusBar.calculateTopPadding() + AppBarHeight + 48.dp)
                    .vividEdge(edges, top = true),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(navigationBar.calculateBottomPadding() + TabBarHeight + 56.dp)
                    .vividEdge(edges, top = false),
            )
        }

        FloatingAppBar(
            style = style,
            onSettings = { showSettings = true },
            onStatusChanged = { barStatus = it },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        FloatingTabBar(
            style = style,
            selected = selectedTab,
            onSelect = { selectedTab = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        SettingsDialog(
            visible = showSettings,
            current = style,
            barStatus = barStatus,
            source = source,
            onApply = {
                style = it
                showSettings = false
            },
            onDismiss = { showSettings = false },
        )
    }
}

private val AppBarHeight = 60.dp
private val TabBarHeight = 64.dp

@Composable
private fun Gallery(source: BackgroundSource, contentPadding: PaddingValues) {
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().backgroundSource(source),
        contentPadding = contentPadding,
        verticalItemSpacing = 10.dp,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(Photos) { photo ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(photo.aspectRatio)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Gray.copy(alpha = 0.2f)),
            ) {
                Image(
                    painter = painterResource(photo.resource),
                    contentDescription = "Photo by ${photo.author}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                BasicText(
                    photo.author,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                    style = TextStyle(fontSize = 11.sp, color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}

@Composable
private fun FloatingAppBar(
    style: GalleryStyle,
    onSettings: () -> Unit,
    onStatusChanged: (BackgroundEffectStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .height(AppBarHeight)
            .vividSurface(style.surface, RoundedCornerShape(30.dp), onStatusChanged = onStatusChanged)
            .padding(start = 22.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            "Vivid Gallery",
            modifier = Modifier.weight(1f),
            style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = style.content),
        )
        IconButton(Icons.Rounded.Settings, "Settings", style.content, onClick = onSettings)
    }
}

@Composable
private fun FloatingTabBar(
    style: GalleryStyle,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        Icons.AutoMirrored.Rounded.List to "Gallery",
        Icons.Rounded.Favorite to "Likes",
        Icons.Rounded.Person to "Profile",
    )
    Row(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 16.dp)
            .height(TabBarHeight)
            .vividSurface(style.surface, CircleShape)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, (icon, label) ->
            val isSelected = index == selected
            Box(
                Modifier
                    .size(width = 64.dp, height = 46.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) style.content.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = icon,
                    contentDescription = label,
                    colorFilter = ColorFilter.tint(if (isSelected) style.content else style.secondaryContent),
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsDialog(
    visible: Boolean,
    current: GalleryStyle,
    barStatus: BackgroundEffectStatus?,
    source: BackgroundSource,
    onApply: (GalleryStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    // In-window overlay rather than a platform Dialog: a separate window would have no backdrop to read.
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.92f),
        exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.96f),
    ) {
        var pending by remember(current) { mutableStateOf(current) }
        Box(
            Modifier
                .fillMaxSize()
                .background(current.scrim)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            // The dialog previews the pending style.
            Column(
                Modifier
                    .padding(24.dp)
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .vividSurface(pending.surface, RoundedCornerShape(32.dp), source = source)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(22.dp),
            ) {
                BasicText("Style", style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = pending.content))
                Spacer(Modifier.height(4.dp))
                BasicText(
                    "Bar effect: ${barStatus?.tier ?: "-"}" + (barStatus?.reason?.let { " ($it)" } ?: ""),
                    style = TextStyle(fontSize = 12.sp, color = pending.secondaryContent),
                )
                Spacer(Modifier.height(14.dp))
                GalleryStyles.forEach { option ->
                    StyleRow(option, selected = option == pending, palette = pending, onClick = { pending = option })
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton("Cancel", pending, primary = false, modifier = Modifier.weight(1f), onClick = onDismiss)
                    DialogButton("Apply", pending, primary = true, modifier = Modifier.weight(1f), onClick = { onApply(pending) })
                }
            }
        }
    }
}

@Composable
private fun StyleRow(option: GalleryStyle, selected: Boolean, palette: GalleryStyle, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) palette.content.copy(alpha = 0.1f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(palette.content.copy(alpha = if (selected) 1f else 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(palette.page))
        }
        Spacer(Modifier.size(12.dp))
        Column {
            BasicText(option.name, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.content))
            BasicText(option.description, style = TextStyle(fontSize = 12.sp, color = palette.secondaryContent))
        }
    }
}

@Composable
private fun DialogButton(text: String, palette: GalleryStyle, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(if (primary) palette.content else palette.content.copy(alpha = 0.1f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (primary) palette.page else palette.content,
            ),
        )
    }
}

@Composable
private fun IconButton(icon: ImageVector, description: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(icon, contentDescription = description, colorFilter = ColorFilter.tint(tint), modifier = Modifier.size(24.dp))
    }
}
