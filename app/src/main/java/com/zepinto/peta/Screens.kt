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
import androidx.compose.foundation.horizontalScroll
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

import kotlinx.coroutines.delay

private val letters = listOf("1", "2", "3")
private val statementColors = listOf(Palette.Aqua, Palette.Sun, Palette.Lilac)

@Composable
fun PetaApp(vm: GameViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val t = state.lang.strings
    var showRules by rememberSaveable { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) vm.onPause()
            if (event == Lifecycle.Event.ON_RESUME) vm.onResume()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val game = state.game
    BackHandler(enabled = game != null) { if (game?.phase == Phase.OVER) vm.quit() else confirmLeave = true }
    BackHandler(enabled = showRules) { showRules = false }

    val tilt = rememberTilt()
    CompositionLocalProvider(LocalStrings provides t, LocalTilt provides tilt, LocalSfx provides vm::play) {
        Backdrop(Modifier.fillMaxSize())
        // the topics are not part of the key: swapping one must not wipe what was already written
        val screenKey = when {
            showRules -> "rules"
            game == null -> "setup"
            else -> "${game.phase}-${game.turn}-${game.guess}"
        }
        key(screenKey) {
            Entering {
                when {
                    showRules -> RulesScreen(onBack = { showRules = false })
                    game == null -> SetupScreen(state, vm, onRules = { showRules = true })
                    game.phase == Phase.PASS_TELLER -> PassScreen(game, game.teller, t.turnOf(game.turn + 1, game.turns), t.tellerHint, vm::ready, onLeave = { confirmLeave = true })
                    game.phase == Phase.WRITE -> WriteScreen(state, game, vm)
                    game.phase == Phase.READ -> ReadScreen(game, state.lang, vm)
                    game.phase == Phase.PASS_VOTER -> PassScreen(game, game.voter, t.voteOf(game.guess + 1, game.guessers.size), t.voterHint, vm::ready, onLeave = null)
                    game.phase == Phase.VOTE -> VoteScreen(game, state.lang, vm::vote)
                    game.phase == Phase.REVEAL -> RevealScreen(game, state.lang, vm)
                    else -> OverScreen(game, onAgain = vm::again, onSetup = vm::quit)
                }
            }
        }
        if (game?.phase == Phase.OVER && !showRules) Confetti(Modifier.fillMaxSize())

        if (confirmLeave) {
            PartyDialog(
                title = t.leaveTitle, text = t.leaveText, confirm = t.leave, dismiss = t.stay,
                onConfirm = { confirmLeave = false; vm.quit() },
                onDismiss = { confirmLeave = false },
            )
        }
    }
}

// ---------------------------------------------------------------- setting up

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupScreen(state: UiState, vm: GameViewModel, onRules: () -> Unit) {
    val t = LocalStrings.current
    val focus = LocalFocusManager.current
    var name by rememberSaveable { mutableStateOf("") }
    val settings = state.settings
    fun add() {
        if (vm.addPlayer(name)) name = ""
    }
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mascot(Modifier.size(96.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Peta", fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(t.tagline, color = Palette.Lilac, fontSize = 14.sp)
            }
            MusicButton(state.musicOn) { vm.setMusic(!state.musicOn) }
            Spacer(Modifier.width(8.dp))
            HelpButton(onRules)
        }
        LanguagePicker(state.lang, vm::setLanguage)

        Text(t.playersTitle(state.names.size), fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(Engine.MAX_NAME) },
                placeholder = { Text(t.nameHint) },
                singleLine = true,
                shape = Pill,
                colors = fieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                modifier = Modifier.weight(1f),
            )
            PillButton(t.add, { add() }, enabled = Engine.canAdd(state.names, name), color = Palette.Aqua, cue = null)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.names.forEachIndexed { i, n ->
                Row(
                    Modifier
                        .clip(Pill)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable { vm.removePlayer(i) }
                        .semantics { contentDescription = t.removePlayer(n) }
                        .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Token(n, i, size = 30.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(n, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text("✕", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                }
            }
        }
        if (state.names.size < Engine.MIN_PLAYERS) Text(t.needPlayers, color = Palette.Sun, fontSize = 14.sp)

        Text(t.decksTitle, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Deck.entries.forEachIndexed { i, deck ->
                Choice("${deck.emoji} ${t.deckName(deck)}", deck in settings.decks, Modifier.weight(1f), color = Palette.avatar(i)) { vm.toggleDeck(deck) }
            }
        }
        if (settings.decks.isEmpty()) Text(t.needDeck, color = Palette.Sun, fontSize = 14.sp)

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t.votingTitle, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("🤫 ${t.votingSecret}", settings.voting == Voting.SECRET, Modifier.weight(1f)) { vm.setVoting(Voting.SECRET) }
                    Choice("🖐️ ${t.votingFingers}", settings.voting == Voting.FINGERS, Modifier.weight(1f)) { vm.setVoting(Voting.FINGERS) }
                }
                Text(if (settings.voting == Voting.SECRET) t.votingSecretDesc else t.votingFingersDesc, fontSize = 13.sp, lineHeight = 17.sp, color = Color.White.copy(alpha = 0.75f))
                Text(t.roundsTitle, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Settings.ROUND_OPTIONS.forEach { n -> Choice("$n×", settings.rounds == n, Modifier.weight(1f)) { vm.setRounds(n) } }
                }
            }
        }
        PillButton("▶  ${t.start}", { focus.clearFocus(); vm.start() }, Modifier.fillMaxWidth(), enabled = Engine.canStart(state.names, settings), color = Palette.Sun, cue = null)
    }
}

// ---------------------------------------------------------------- passing the phone

@Composable
private fun PassScreen(game: Game, player: Int, header: String, hint: String, onReady: () -> Unit, onLeave: (() -> Unit)?) {
    val t = LocalStrings.current
    val p = game.players[player]
    Page(scroll = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(header, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
            if (onLeave != null) TextButton(onClick = onLeave) { Text(t.leave, color = Palette.Coral, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            Token(p.name, player, size = 110.dp)
            Text(t.passTo(p.name), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("🙈 $hint", color = Palette.Lilac, textAlign = TextAlign.Center)
        }
        PillButton(t.itsMe(p.name), onReady, Modifier.fillMaxWidth(), color = Palette.avatar(player), cue = null)
    }
}

// ---------------------------------------------------------------- the teller writes

@Composable
private fun WriteScreen(state: UiState, game: Game, vm: GameViewModel) {
    val t = LocalStrings.current
    val focus = LocalFocusManager.current
    var texts by rememberSaveable { mutableStateOf(List(Engine.HAND) { "" }) }
    var lie by rememberSaveable { mutableStateOf(-1) }
    val ok = Engine.canWrite(texts, lie.takeIf { it >= 0 })
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mascot(Modifier.size(64.dp), mood = if (lie >= 0) 1f else 0f)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(t.writeTitle, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(game.players[game.teller].name, color = Palette.avatar(game.teller), fontWeight = FontWeight.SemiBold)
            }
        }
        Text(t.writeHint, color = Palette.Lilac, fontSize = 14.sp, lineHeight = 18.sp)
        game.hand.forEachIndexed { i, topic ->
            val isLie = lie == i
            Panel(Modifier.fillMaxWidth(), tint = if (isLie) Palette.Pink else Color.White) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${topic.deck.emoji} ${topic.say(state.lang)}", fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { texts = texts.toMutableList().also { it[i] = "" }; vm.swap(i) }, enabled = game.stack.isNotEmpty(), modifier = Modifier.semantics { contentDescription = t.swapTopic }) {
                            Text("↻", color = Palette.Aqua, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                    }
                    OutlinedTextField(
                        value = texts[i],
                        onValueChange = { v -> texts = texts.toMutableList().also { it[i] = v.replace("\n", " ").take(Engine.MAX_TEXT) } },
                        placeholder = { Text(t.answerHint) },
                        maxLines = 3,
                        shape = Soft,
                        colors = fieldColors(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (i == Engine.HAND - 1) ImeAction.Done else ImeAction.Next),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Choice(if (isLie) "🤥 ${t.thisIsTheLie}" else "✓ ${t.truth}", isLie, Modifier.fillMaxWidth(), color = Palette.Pink) { lie = if (isLie) -1 else i }
                }
            }
        }
        if (!ok) Text(t.needThree, color = Palette.Sun, fontSize = 14.sp)
        PillButton(t.done, { focus.clearFocus(); vm.write(texts, lie) }, Modifier.fillMaxWidth(), enabled = ok, color = Palette.Sun, cue = null)
    }
}

// ---------------------------------------------------------------- the statements

/** One of the three statements: its number, the topic and what the teller wrote. */
@Composable
private fun StatementCard(index: Int, statement: Statement, lang: Lang, tint: Color = statementColors[index], mark: String = letters[index], trailing: @Composable () -> Unit = {}) {
    Panel(Modifier.fillMaxWidth(), tint = tint) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(tint, CircleShape), contentAlignment = Alignment.Center) {
                Text(mark, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Palette.Ink)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(statement.topic.say(lang), fontSize = 13.sp, lineHeight = 17.sp, color = Color.White.copy(alpha = 0.7f))
                Text(statement.text, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
            }
            trailing()
        }
    }
}

@Composable
private fun ReadScreen(game: Game, lang: Lang, vm: GameViewModel) {
    val t = LocalStrings.current
    val sfx = LocalSfx.current
    val teller = game.players[game.teller]
    // with fingers: three, two, one, show them
    var count by remember { mutableStateOf(0) }
    LaunchedEffect(count) {
        if (count > 0) {
            sfx(Cue.TICK, 1f + (3 - count) * 0.12f)
            delay(800)
            if (count == 1) vm.guess() else count -= 1
        }
    }
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (count > 0) {
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) { Text("$count", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = Palette.Sun) }
            } else {
                Mascot(Modifier.size(72.dp), mood = 0.5f)
            }
            Spacer(Modifier.width(8.dp))
            Text(t.readTitle(teller.name), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        game.statements.forEachIndexed { i, s -> StatementCard(i, s, lang) }
        Text(t.readHint, color = Palette.Lilac, fontSize = 14.sp, lineHeight = 18.sp)
        if (game.settings.voting == Voting.SECRET) {
            PillButton("🤫  ${t.voteButton}", vm::guess, Modifier.fillMaxWidth(), color = Palette.Sun, cue = null)
        } else {
            PillButton("🖐️  ${t.fingersButton}", { if (count == 0) count = 3 }, Modifier.fillMaxWidth(), enabled = count == 0, color = Palette.Sun, cue = null)
        }
    }
}

@Composable
private fun VoteScreen(game: Game, lang: Lang, onVote: (Int) -> Unit) {
    val t = LocalStrings.current
    Page {
        Text(t.whichLie(game.players[game.voter].name), fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp)
        game.statements.forEachIndexed { i, s ->
            Press3D({ onVote(i) }, Modifier.fillMaxWidth(), color = statementColors[i], radius = 22.dp, depth = 6.dp, cue = null, padding = PaddingValues(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).background(Color.Black.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                        Text(letters[i], fontWeight = FontWeight.Bold, color = Palette.Ink)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.topic.say(lang), fontSize = 13.sp, lineHeight = 17.sp, color = Palette.Ink.copy(alpha = 0.7f))
                        Text(s.text, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- which one was the fib

@Composable
private fun RevealScreen(game: Game, lang: Lang, vm: GameViewModel) {
    val t = LocalStrings.current
    val fingers = game.settings.voting == Voting.FINGERS
    val teller = game.players[game.teller]
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mascot(Modifier.size(72.dp), mood = 1f)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(t.theLieWas, color = Palette.Lilac)
                Text(
                    if (fingers) "🤥 ${letters[game.lie]}" else t.fooledCount(teller.name, game.gains[game.teller] ?: 0),
                    fontSize = if (fingers) 34.sp else 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = Palette.Sun,
                )
            }
        }
        game.statements.forEachIndexed { i, s ->
            StatementCard(i, s, lang, tint = if (s.lie) Palette.Pink else Palette.Mint, mark = if (s.lie) "🤥" else "✓") {
                // who thought this one was the fib
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    game.votes.forEach { (player, choice) -> if (choice == i) Token(game.players[player].name, player, size = 26.dp) }
                }
            }
        }
        if (fingers) {
            Text("🕵️ ${t.whoWasRight}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(t.whoWasRightHint, color = Palette.Lilac, fontSize = 14.sp)
            game.guessers.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { i ->
                        val on = i in game.right
                        Press3D({ vm.mark(i) }, Modifier.weight(1f), color = if (on) Palette.Mint else Color(0xFF4A3F7A), radius = 20.dp, depth = 5.dp, cue = null, padding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)) {
                            Text((if (on) "✓ " else "") + game.players[i].name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = if (on) Palette.Ink else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                game.players.forEachIndexed { i, p ->
                    val gain = game.gains[i] ?: 0
                    if (gain > 0) Chip("${p.name} +$gain", Palette.avatar(i))
                }
            }
        }
        PillButton(
            if (game.last) "🏆  ${t.seeResult}" else t.nextTeller(game.players[game.order[(game.turn + 1) % game.players.size]].name) + "  ▶",
            vm::next, Modifier.fillMaxWidth(), color = Palette.Sun, cue = null,
        )
    }
}

// ---------------------------------------------------------------- the end

@Composable
private fun OverScreen(game: Game, onAgain: () -> Unit, onSetup: () -> Unit) {
    val t = LocalStrings.current
    val standings = Engine.standings(game.players) { it.score }
    val winners = standings.filter { it.first == 1 }.map { it.second.name }
    fun best(value: (Player) -> Int) = Engine.standings(game.players, value).filter { it.first == 1 && value(it.second) > 0 }.joinToString(", ") { it.second.name }
    Page {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Mascot(Modifier.size(140.dp), mood = 1f)
            Text(t.overTitle, color = Palette.Lilac)
            Text(
                if (winners.size == 1) t.wins(winners[0]) else t.tie,
                fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = Palette.Sun,
            )
        }
        best { it.fooled }.takeIf { it.isNotEmpty() }?.let { Chip("🤥 " + t.bestLiar(it), Palette.Pink) }
        best { it.caught }.takeIf { it.isNotEmpty() }?.let { Chip("🕵️ " + t.bestDetector(it), Palette.Mint) }
        Text(t.scoresTitle, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        standings.forEach { (place, p) ->
            val i = game.players.indexOf(p)
            Panel(Modifier.fillMaxWidth(), tint = if (place == 1) Palette.Sun else Color.White) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(when (place) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "$place." }, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
                    Token(p.name, i, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("🤥 ${p.fooled}   🕵️ ${p.caught}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    }
                    Text(t.points(p.score), fontWeight = FontWeight.Bold, color = Palette.Sun)
                }
            }
        }
        PillButton(t.playAgain, onAgain, Modifier.fillMaxWidth(), color = Palette.Sun, cue = null)
        TextButton(onClick = onSetup, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(t.changeSetup, color = Palette.Aqua, fontWeight = FontWeight.Bold) }
    }
}
