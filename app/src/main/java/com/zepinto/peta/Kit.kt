package com.zepinto.peta

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sin


// Pieces every screen uses. The look is the one of the other pass-the-phone games.

// ---------------------------------------------------------------- shared pieces

/** A screen arriving: it fades in and rises a little. */
@Composable
fun Entering(content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(260)) }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = a.value
            translationY = (1f - a.value) * 22.dp.toPx()
        }
    ) { content() }
}

@Composable
fun Page(scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun Waiting(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CircularProgressIndicator(color = Palette.Aqua)
            Text(text, color = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
fun Chip(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        maxLines = 1,
        modifier = modifier.background(color.copy(alpha = 0.26f), Pill).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
fun HelpButton(onClick: () -> Unit) {
    val t = LocalStrings.current
    Press3D(onClick, Modifier.defaultMinSize(46.dp, 50.dp).semantics { contentDescription = t.rulesButton }, color = Palette.Sun, depth = 4.dp, padding = PaddingValues(0.dp)) {
        Text("?", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
    }
}

/** Music on or off. The sound effects stay on. */
@Composable
fun MusicButton(on: Boolean, onClick: () -> Unit) {
    val t = LocalStrings.current
    Press3D(onClick, Modifier.defaultMinSize(46.dp, 50.dp).semantics { contentDescription = t.musicButton }, color = if (on) Palette.Aqua else Color(0xFF4A3F7A), depth = 4.dp, padding = PaddingValues(0.dp)) {
        Text(if (on) "🎵" else "🔇", fontSize = 19.sp)
    }
}

@Composable
fun PartyDialog(title: String, text: String, confirm: String, dismiss: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Violet,
        titleContentColor = Color.White,
        textContentColor = Color.White.copy(alpha = 0.85f),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = Palette.Sun, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss, color = Palette.Aqua, fontWeight = FontWeight.Bold) } },
    )
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Palette.Aqua,
    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
    focusedContainerColor = Color.Black.copy(alpha = 0.25f),
    unfocusedContainerColor = Color.Black.copy(alpha = 0.25f),
    cursorColor = Palette.Aqua,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedPlaceholderColor = Color.White.copy(alpha = 0.5f),
    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.5f),
)

@Composable
fun LanguagePicker(selected: Lang, onSelect: (Lang) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Lang.entries.forEach { lang ->
            val on = lang == selected
            Row(
                Modifier
                    .weight(1f)
                    .clip(Pill)
                    .background(if (on) Palette.Aqua.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                    .border(2.dp, if (on) Palette.Aqua else Color.Transparent, Pill)
                    .clickable { onSelect(lang) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(lang.flag, fontSize = 18.sp)
                Spacer(Modifier.width(6.dp))
                Text(lang.label, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}

/** A choice among a few values: the one that is on is filled. */
@Composable
fun Choice(text: String, on: Boolean, modifier: Modifier = Modifier, color: Color = Palette.Sun, onClick: (() -> Unit)?) {
    Text(
        text,
        color = if (on) Palette.Ink else Color.White,
        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        fontSize = 14.sp,
        maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(Pill)
            .background(if (on) color else Color.White.copy(alpha = 0.10f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

// ---------------------------------------------------------------- rules

@Composable
fun RulesScreen(onBack: () -> Unit) {
    val t = LocalStrings.current
    Page {
        TextButton(onClick = onBack) { Text("← ${t.back}", color = Palette.Aqua, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        Text("📖 ${t.rulesTitle}", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        t.rulesSections.forEach { section ->
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${section.emoji}  ${section.title}", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Palette.Sun)
                    section.lines.forEach { line ->
                        Row {
                            Text("•", color = Palette.Lilac, modifier = Modifier.width(18.dp))
                            Text(line, color = Color.White.copy(alpha = 0.9f))
                        }
                    }
                }
            }
        }
    }
}
