@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.openvid.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.Role as SemRole
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

const val STARTER = "Make a video from my photos, matching the pacing and mood of the reference clip."
data class MenuState(val msg: Message, val rect: Rect)

@Composable
fun ChatScreen(vm: ChatViewModel, dark: Boolean, onToggleTheme: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val chat = vm.current
    var text by rememberSaveable(chat.id) { mutableStateOf("") }
    val atts = remember(chat.id) { mutableStateListOf<Attach>() }
    var attachOpen by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<MenuState?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    val speaker = remember { Speaker(ctx) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    BackHandler(enabled = menu != null) { menu = null }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
        uris.forEach { atts += Attach(it, ctx.nameOf(it), ctx.kindOf(it)) }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { atts += Attach(it, ctx.nameOf(it), ctx.kindOf(it)) }
    }
    val send = {
        if (text.isNotBlank() || atts.isNotEmpty()) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            vm.send(text, atts.toList()); text = ""; atts.clear(); attachOpen = false
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            DrawerContent(vm, dark, onToggleTheme, onSettings = { showSettings = true; scope.launch { drawer.close() } }) { scope.launch { drawer.close() } }
        }
    ) {
        Box(Modifier.fillMaxSize().background(cs.background)) {
            GlowBackground(chat.messages.isEmpty())
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                TopBar(chat, onMenu = { scope.launch { drawer.open() } }, onNew = { vm.newChat() })
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        chat.messages.isEmpty(),
                        transitionSpec = { fadeIn(tween(450, 120)) togetherWith fadeOut(tween(220)) },
                        label = "content"
                    ) { empty ->
                        if (empty) Home(vm.userName, chat.id) { text = STARTER; attachOpen = true }
                        else MessageList(chat, speaker, vm, onLong = { m, r -> menu = MenuState(m, r) })
                    }
                    if (attachOpen) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { attachOpen = false } })
                }
                if (!vm.aiReady) {
                    NoKeyBanner(onOpen = { showSettings = true })
                }
                Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).fillMaxWidth()
                    .navigationBarsPadding().padding(12.dp)) {
                    var h by remember { mutableIntStateOf(0) }
                    Composer(
                        text, { text = it }, atts, vm.streaming, attachOpen,
                        onPlus = { attachOpen = !attachOpen }, onRemove = { atts.remove(it) },
                        onSend = send, onStop = { vm.stop() },
                        modifier = Modifier.onSizeChanged { h = it.height }
                    )
                    androidx.compose.animation.AnimatedVisibility(
                        attachOpen,
                        Modifier.align(Alignment.BottomStart).offset { IntOffset(0, -(h + 10.dp.roundToPx())) },
                        enter = scaleIn(spring(0.7f, 500f), 0.7f, TransformOrigin(0f, 1f)) + fadeIn(tween(140)),
                        exit = scaleOut(tween(140), 0.85f, TransformOrigin(0f, 1f)) + fadeOut(tween(110))
                    ) {
                        AttachMenu(
                            onPhotos = { attachOpen = false; photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                            onFiles = { attachOpen = false; filePicker.launch(arrayOf("*/*")) }
                        )
                    }
                }
            }
            if (showSettings) SettingsDialog(vm) { showSettings = false }
            MessageMenuOverlay(
                menu, onDismiss = { menu = null },
                onCopy = { clipboard.setText(AnnotatedString(it.text)); menu = null },
                onEdit = { text = vm.editFrom(it.id); menu = null },
                onDelete = { vm.delete(it.id); menu = null }
            )
        }
    }
}

/* ---------------- top bar / home ---------------- */
@Composable
private fun TopBar(chat: Chat, onMenu: () -> Unit, onNew: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        CircleButton(Icons.Outlined.Menu, "Open menu", onMenu)
        Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            AnimatedContent(chat.title.takeIf { chat.messages.isNotEmpty() }, label = "title",
                transitionSpec = { (fadeIn(tween(300)) + slideInVertically { it / 3 }) togetherWith fadeOut(tween(150)) }) { t ->
                if (t != null) Text(t, style = AppType.label.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        CircleButton(Icons.Outlined.Edit, "New chat", onNew)
    }
}

@Composable
private fun CircleButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.9f else 1f, spring(0.5f, 600f), label = "cb")
    Box(Modifier.size(48.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        .clickable(src, null, onClickLabel = label, role = SemRole.Button, onClick = onClick), Alignment.Center) {
        OpenVidIcon(icon, label, Modifier.size(22.dp))
    }
}

@Composable
private fun Home(userName: String, key: Any, onStarter: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val greeting = remember(key) { listOf("Hey there", "Hello", "Welcome back", "Good to see you").random() }
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Sparkle(key, Modifier.size(54.dp))
        Spacer(Modifier.height(26.dp))
        RevealText("$greeting, $userName", key, AppType.greeting, 250)
        Spacer(Modifier.height(10.dp))
        RevealText("What can I do for you today?", key, AppType.sub, 750, cs.onSurfaceVariant)
        Spacer(Modifier.height(30.dp))
        Box(Modifier.reveal(key, 1500).heightIn(min = 48.dp).clip(CircleShape).background(cs.surfaceContainerLowest)
            .border(1.dp, cs.outlineVariant, CircleShape).clickable(onClick = onStarter).padding(horizontal = 20.dp), Alignment.Center) {
            Text("Make a video from photos and a clip", style = AppType.label.copy(fontSize = 14.sp), color = cs.primary)
        }
    }
}

/* ---------------- message list ---------------- */
@Composable
private fun MessageList(chat: Chat, speaker: Speaker, vm: ChatViewModel, onLong: (Message, Rect) -> Unit) {
    val state = rememberLazyListState()
    val msgs = chat.messages
    val seen = remember(chat.id) { msgs.map { it.id }.toMutableSet() }
    var follow by remember { mutableStateOf(true) }
    val lastLen = msgs.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { moving ->
            if (moving) follow = false else if (!state.canScrollForward) follow = true
        }
    }
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) { follow = true; state.animateScrollToItem(msgs.lastIndex) } }
    LaunchedEffect(lastLen) { if (follow) state.scrollBy(100_000f) }
    val showJump by remember { derivedStateOf { state.canScrollForward } }

    Box(Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        LazyColumn(state = state, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.fillMaxSize()) {
            items(msgs, key = { it.id }) { m ->
                val animate = remember(m.id) { val a = m.id !in seen; seen.add(m.id); a }
                if (m.role == Role.User) UserMessage(m, Modifier.animateItem().entrance(animate, 56.dp, TransformOrigin(1f, 1f)), onLong)
                else AiMessage(m, Modifier.animateItem().entrance(animate, 14.dp, TransformOrigin(0f, 0f)), speaker, vm)
            }
        }
        AnimatedVisibility(showJump, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            enter = scaleIn(spring(0.6f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
            val scope = rememberCoroutineScope()
            Box(Modifier.size(44.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .clickable(onClickLabel = "Jump to latest") { scope.launch { follow = true; state.animateScrollToItem(msgs.lastIndex) } }, Alignment.Center) {
                OpenVidIcon(Icons.Filled.ArrowDownward, "Jump to latest", Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun Modifier.entrance(play: Boolean, rise: Dp, origin: TransformOrigin): Modifier {
    val p = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) { if (play) p.animateTo(1f, spring(0.78f, Spring.StiffnessMediumLow)) }
    val px = with(LocalDensity.current) { rise.toPx() }
    return graphicsLayer {
        alpha = (p.value * 1.6f).coerceIn(0f, 1f)
        translationY = (1f - p.value) * px
        val s = 0.88f + 0.12f * p.value; scaleX = s; scaleY = s; transformOrigin = origin
    }
}

@Composable
private fun UserMessage(m: Message, modifier: Modifier, onLong: (Message, Rect) -> Unit) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (m.attachments.isNotEmpty()) {
            FlowRow(Modifier.widthIn(max = 300.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                m.attachments.forEach { a -> if (a.kind == Kind.File) FileCard(a, Modifier.width(220.dp)) else Thumb(a, 112.dp) }
            }
        }
        if (m.text.isNotBlank()) UserBubble(m.text, { onLong(m, it) })
    }
}

@Composable
private fun UserBubble(text: String, onLong: ((Rect) -> Unit)?, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var rect by remember { mutableStateOf(Rect.Zero) }
    var pressed by remember { mutableStateOf(false) }
    val sc by animateFloatAsState(if (pressed) 0.96f else 1f, spring(0.6f, 500f), label = "ub")
    Text(text, style = AppType.body, color = cs.onSurface, modifier = modifier.widthIn(max = 300.dp)
        .onGloballyPositioned { rect = it.boundsInRoot() }
        .graphicsLayer { scaleX = sc; scaleY = sc }
        .clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp)).background(cs.surfaceContainerHigh)
        .pointerInput(onLong != null) {
            if (onLong != null) detectTapGestures(
                onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                onLongPress = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLong(rect) })
        }.padding(horizontal = 16.dp, vertical = 11.dp))
}

@Composable
private fun AiMessage(m: Message, modifier: Modifier, speaker: Speaker, vm: ChatViewModel) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1600); copied = false } }
    Column(modifier.fillMaxWidth()) {
        m.requestId?.let { com.openvid.ai.presentation.ActivityPanel(it, Modifier.padding(bottom = 12.dp)) }
        if (m.thinking && m.text.isEmpty()) ThinkingDots() else if (m.text.isNotEmpty()) com.openvid.ai.presentation.StreamingMessage(m.text, m.streaming)
        m.error?.let { err ->
            val cs = MaterialTheme.colorScheme
            Row(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(cs.error.copy(alpha = 0.12f)).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OpenVidIcon(Icons.Outlined.ErrorOutline, null, Modifier.size(18.dp), tint = cs.error)
                Text(err.message, style = AppType.label, color = cs.error, modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp, vertical = 10.dp))
                if (err.retryable) TextButton({ vm.retry(m.id) }) { Text("Retry") }
            }
        }
        AnimatedVisibility(!m.streaming && m.text.isNotEmpty(),
            enter = expandVertically(spring(0.85f, 380f)) + fadeIn(tween(350, 100))) {
            val speaking = speaker.speakingId == m.id
            Row(Modifier.padding(top = 6.dp).offset(x = (-10).dp)) {
                ActionIcon(if (speaking) Icons.Filled.VolumeUp else Icons.Outlined.VolumeUp, "Read aloud", speaking) { speaker.toggle(m.id, m.text) }
                ActionIcon(if (m.feedback == 1) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUpOffAlt, "Good response", m.feedback == 1) { vm.feedback(m.id, 1) }
                ActionIcon(if (m.feedback == -1) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDownOffAlt, "Bad response", m.feedback == -1) { vm.feedback(m.id, -1) }
                ActionIcon(if (copied) Icons.Filled.Check else Icons.Outlined.ContentCopy, "Copy", copied) { clipboard.setText(AnnotatedString(m.text)); copied = true }
            }
        }
    }
}

@Composable
private fun ActionIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.82f else 1f, spring(0.45f, 700f), label = "ai")
    val tint by animateColorAsState(if (active) cs.primary else cs.onSurfaceVariant, tween(200), label = "t")
    Box(Modifier.size(44.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape)
        .clickable(src, ripple(), onClickLabel = label, role = SemRole.Button, onClick = onClick), Alignment.Center) {
        AnimatedContent(icon, transitionSpec = { (scaleIn(spring(0.5f, 500f)) + fadeIn(tween(120))) togetherWith (scaleOut(tween(90)) + fadeOut(tween(90))) }, label = "icon") {
            OpenVidIcon(it, label, Modifier.size(21.dp), tint = tint)
        }
    }
}

/* ---------------- attachments ---------------- */
@Composable
private fun Thumb(a: Attach, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        AsyncImage(a.uri, a.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (a.kind == Kind.Video) Box(Modifier.align(Alignment.Center).size(30.dp).background(Color.Black.copy(.55f), CircleShape), Alignment.Center) {
            OpenVidIcon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp), tint = Color.White)
        }
    }
}

@Composable
private fun FileCard(a: Attach, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.height(64.dp).clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerHigh).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(40.dp).background(cs.primaryContainer, RoundedCornerShape(12.dp)), Alignment.Center) {
            OpenVidIcon(Icons.Outlined.Description, null, tint = cs.primary)
        }
        Text(a.name, style = AppType.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AttachMenu(onPhotos: () -> Unit, onFiles: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(Modifier.width(236.dp), RoundedCornerShape(22.dp), cs.surfaceContainerLowest, shadowElevation = 12.dp,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(.6f))) {
        Column(Modifier.padding(6.dp)) {
            MenuRow(Icons.Outlined.Image, "Photos & videos", onClick = onPhotos)
            MenuRow(Icons.Outlined.Description, "Files", onClick = onFiles)
        }
    }
}

@Composable
private fun MenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: Color = Color.Unspecified, iconAtEnd: Boolean = false, onClick: () -> Unit) {
    val c = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color
    Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (!iconAtEnd) { OpenVidIcon(icon, null, tint = c, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(14.dp)) }
        Text(label, style = AppType.body, color = c, modifier = Modifier.weight(1f))
        if (iconAtEnd) OpenVidIcon(icon, null, tint = c, modifier = Modifier.size(22.dp))
    }
}

/* ---------------- composer ---------------- */
@Composable
private fun Composer(
    text: String, onText: (String) -> Unit, atts: List<Attach>, streaming: Boolean, plusOpen: Boolean,
    onPlus: () -> Unit, onRemove: (Attach) -> Unit, onSend: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = cs.background.luminance() < 0.5f
    Surface(
        modifier.fillMaxWidth().animateContentSize(spring(0.82f, Spring.StiffnessMediumLow)),
        RoundedCornerShape(28.dp), cs.surfaceContainerLowest,
        shadowElevation = if (isDark) 0.dp else 10.dp, border = BorderStroke(1.dp, cs.outlineVariant.copy(.6f))
    ) {
        Column {
            AnimatedVisibility(atts.isNotEmpty(),
                enter = expandVertically(spring(0.85f, 400f)) + fadeIn(), exit = shrinkVertically(tween(200)) + fadeOut(tween(150))) {
                LazyRow(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(atts, key = { it.uri.toString() }) { a ->
                        Box(Modifier.animateItem()) {
                            if (a.kind == Kind.File) FileCard(a, Modifier.width(190.dp)) else Thumb(a, 72.dp)
                            Box(Modifier.align(Alignment.TopEnd).offset(10.dp, (-10).dp).size(40.dp)
                                .clickable(onClickLabel = "Remove ${a.name}") { onRemove(a) }, Alignment.Center) {
                                Box(Modifier.size(22.dp).background(Color.Black.copy(.7f), CircleShape), Alignment.Center) {
                                    OpenVidIcon(Icons.Filled.Close, "Remove ${a.name}", Modifier.size(13.dp), tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)) {
                if (text.isEmpty()) Text("Ask Open-Vid", style = AppType.body.copy(fontSize = 17.sp), color = cs.onSurfaceVariant)
                // Default IME action = newline: Enter adds a new line and the card grows upward (max 6 lines).
                BasicTextField(text, onText, maxLines = 6, cursorBrush = SolidColor(cs.primary),
                    textStyle = AppType.body.copy(fontSize = 17.sp, color = cs.onSurface), modifier = Modifier.fillMaxWidth())
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val rot by animateFloatAsState(if (plusOpen) 135f else 0f, spring(0.6f, 450f), label = "plus")
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Attach", onClick = onPlus), Alignment.Center) {
                    OpenVidIcon(Icons.Outlined.Add, "Attach files", Modifier.size(26.dp).graphicsLayer { rotationZ = rot })
                }
                Spacer(Modifier.weight(1f))
                SendButton(text.isNotBlank() || atts.isNotEmpty(), streaming, onSend, onStop)
            }
        }
    }
}

@Composable
private fun SendButton(enabled: Boolean, streaming: Boolean, onSend: () -> Unit, onStop: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val active = enabled || streaming
    val bg by animateColorAsState(if (active) cs.primary else cs.surfaceContainerHigh, tween(240), label = "bg")
    val fg by animateColorAsState(if (active) cs.onPrimary else cs.onSurfaceVariant.copy(.6f), tween(240), label = "fg")
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.86f else 1f, spring(0.45f, 600f), label = "s")
    Box(Modifier.size(44.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape).background(bg)
        .clickable(src, null, enabled = active, onClickLabel = if (streaming) "Stop" else "Send", role = SemRole.Button) { if (streaming) onStop() else onSend() },
        Alignment.Center) {
        AnimatedContent(streaming, label = "morph",
            transitionSpec = { (scaleIn(spring(0.5f, Spring.StiffnessMedium)) + fadeIn(tween(120))) togetherWith (scaleOut(tween(100)) + fadeOut(tween(100))) }) { st ->
            if (st) Box(Modifier.size(14.dp).background(fg, RoundedCornerShape(3.dp)))
            else OpenVidIcon(Icons.Filled.ArrowUpward, "Send", tint = fg)
        }
    }
}

/* ---------------- long-press popup ---------------- */
@Composable
private fun MessageMenuOverlay(state: MenuState?, onDismiss: () -> Unit, onCopy: (Message) -> Unit, onEdit: (Message) -> Unit, onDelete: (Message) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var last by remember { mutableStateOf(state) }
    if (state != null) last = state
    val visible = state != null
    val d = LocalDensity.current
    val screenH = LocalConfiguration.current.screenHeightDp
    AnimatedVisibility(visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(170))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(.5f)).pointerInput(Unit) { detectTapGestures { onDismiss() } })
    }
    val s = last ?: return
    val r = s.rect
    val menuW = 224.dp; val menuH = 3 * 52.dp + 12.dp
    val below = with(d) { r.bottom + (menuH + 24.dp).toPx() < screenH.dp.toPx() }
    val origin = TransformOrigin(1f, if (below) 0f else 1f)
    val mx = with(d) { (r.right - menuW.toPx()).coerceAtLeast(16.dp.toPx()) }
    val my = with(d) { if (below) r.bottom + 12.dp.toPx() else r.top - 12.dp.toPx() - menuH.toPx() }

    AnimatedVisibility(visible, Modifier.offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) },
        enter = scaleIn(spring(0.55f, 500f), 0.97f, TransformOrigin(1f, 0.5f)), exit = fadeOut(tween(120))) {
        UserBubble(s.msg.text, null, Modifier.width(with(d) { r.width.toDp() }))
    }
    AnimatedVisibility(visible, Modifier.offset { IntOffset(mx.roundToInt(), my.roundToInt()) },
        enter = scaleIn(spring(0.62f, 520f), 0.6f, origin) + fadeIn(tween(150)),
        exit = scaleOut(tween(150), 0.8f, origin) + fadeOut(tween(120))) {
        Surface(Modifier.width(menuW), RoundedCornerShape(24.dp), cs.surfaceContainerLowest, shadowElevation = 16.dp) {
            Column(Modifier.padding(6.dp)) {
                MenuRow(Icons.Outlined.ContentCopy, "Copy", iconAtEnd = true) { onCopy(s.msg) }
                MenuRow(Icons.Outlined.Edit, "Edit", iconAtEnd = true) { onEdit(s.msg) }
                MenuRow(Icons.Outlined.Delete, "Delete", cs.error, iconAtEnd = true) { onDelete(s.msg) }
            }
        }
    }
}

/* ---------------- drawer ---------------- */
@Composable
private fun DrawerContent(vm: ChatViewModel, dark: Boolean, onToggle: () -> Unit, onSettings: () -> Unit, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    ModalDrawerSheet(Modifier.width(320.dp), drawerContainerColor = cs.background) {
        Column(Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 20.dp, top = 8.dp)) {
                Sparkle(Unit, Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Text("Open-Vid", style = AppType.sub.copy(fontSize = 22.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Start))
            }
            Row(Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(cs.surfaceContainerLow)
                .clickable { vm.newChat(); onClose() }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                OpenVidIcon(Icons.Outlined.Edit, null, Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)); Text("New chat", style = AppType.body)
            }
            Text("Recent", style = AppType.label, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, top = 24.dp, bottom = 8.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(vm.chats, key = { it.id }) { c ->
                    val sel = c === vm.current
                    Text(c.title, style = AppType.body, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.animateItem().fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (sel) cs.surfaceContainerHigh else Color.Transparent)
                            .clickable { vm.open(c); onClose() }.padding(horizontal = 14.dp, vertical = 12.dp))
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onSettings).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OpenVidIcon(Icons.Outlined.Settings, null); Text("AI settings", style = AppType.body, modifier = Modifier.padding(start = 14.dp))
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                OpenVidIcon(if (dark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode, null, Modifier.padding(start = 8.dp))
                Text(if (dark) "Dark mode" else "Light mode", style = AppType.body, modifier = Modifier.weight(1f).padding(start = 14.dp))
                Switch(dark, { onToggle() })
            }
        }
    }
}

/** Shown above the composer while no API key is saved: without it every request fails with nothing on screen. */
@Composable
private fun NoKeyBanner(onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp)).background(cs.primary.copy(alpha = 0.10f)).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OpenVidIcon(Icons.Outlined.Key, null, Modifier.size(18.dp), tint = cs.primary)
        Text("Add your API key to start", style = AppType.label, color = cs.onSurface, modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 12.dp))
        TextButton(onClick = onOpen) { Text("Add key") }
    }
}
