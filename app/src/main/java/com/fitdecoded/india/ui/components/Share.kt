package com.fitdecoded.india.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fitdecoded.india.AppContainer
import com.fitdecoded.india.backup.ShareCard
import com.fitdecoded.india.backup.ShareCardExporter
import com.fitdecoded.india.backup.ShareCardExporter.Target
import com.fitdecoded.india.backup.ShareCardRenderer
import com.fitdecoded.india.backup.ShareDesign
import com.fitdecoded.india.backup.ShareLinks
import com.fitdecoded.india.backup.ShareLook
import com.fitdecoded.india.backup.ShareQuotes
import com.fitdecoded.india.backup.ShareSize
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.i18n.Translator
import com.fitdecoded.india.ui.i18n.tr
import com.fitdecoded.india.ui.theme.DarkPalette
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The app-wide social share entry point: a share icon that opens the share page.
 * [build] gathers the numbers when tapped, so the card always shows current data; return null if there is nothing to share.
 */
@Composable
fun ShareButton(description: String, build: suspend AppContainer.() -> ShareCard?) {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) { Icon(Icons.Default.Share, description, tint = FD.Accent) }
    if (open) ShareSheet(description, onDismiss = { open = false }) { listOfNotNull(build()) }
}

/** Remembers the last size, and the last look of each kind of card. */
private class ShareChoices(context: Context) {
    private val prefs = context.getSharedPreferences("fd_share", Context.MODE_PRIVATE)
    var size: ShareSize
        get() = ShareSize.entries.firstOrNull { it.name == prefs.getString("size", null) } ?: ShareSize.STORY
        set(v) = prefs.edit().putString("size", v.name).apply()

    fun look(kind: ShareCard.Kind): ShareLook = ShareLook.entries.firstOrNull { it.name == prefs.getString("look_$kind", null) } ?: when (kind) {
        ShareCard.Kind.RECORD -> ShareLook.GREEN
        ShareCard.Kind.WEEK -> ShareLook.LIGHT
        else -> ShareLook.DARK
    }
    fun setLook(kind: ShareCard.Kind, look: ShareLook) = prefs.edit().putString("look_$kind", look.name).apply()

    /** A different quote each time the page opens. */
    fun nextQuote(): Int = prefs.getInt("quote", 0).also { prefs.edit().putInt("quote", it + 1).apply() }
}

private val P = DarkPalette

/** The share page. It is always dark, so the card is the brightest thing on it. */
@Composable
fun ShareSheet(title: String, onDismiss: () -> Unit, build: suspend AppContainer.() -> List<ShareCard>) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    var cards by remember { mutableStateOf<List<ShareCard>?>(null) }
    LaunchedEffect(Unit) {
        val built = try { ctx.container.build() } catch (e: CancellationException) { throw e } catch (e: Exception) { actions.toast(friendlyMessage(e)); onDismiss(); return@LaunchedEffect }
        if (built.isEmpty()) { actions.toast("Nothing to share yet. Log something first."); onDismiss() } else cards = built
    }
    val ready = cards ?: return
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = P.bg, contentColor = P.text) { SharePage(title, ready, onDismiss) }
    }
}

@Composable
private fun SharePage(title: String, cards: List<ShareCard>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val choices = remember { ShareChoices(ctx) }
    val renderer = remember { ShareCardRenderer(ctx.applicationContext) }
    val exporter = remember { ShareCardExporter(ctx, renderer) }

    var tab by remember { mutableIntStateOf(0) }
    var showPrivate by remember { mutableStateOf(false) }
    val card = cards[tab].let { if (showPrivate) it.private?.card ?: it else it }
    var size by remember { mutableStateOf(choices.size) }
    var quoteIndex by remember { mutableIntStateOf(choices.nextQuote()) }
    var quoteOn by remember { mutableStateOf(true) }
    var hidden by remember(tab) { mutableStateOf(emptySet<String>()) }
    var caption by remember(card) { mutableStateOf(ShareLinks.caption(card.caption)) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var editing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun toast(msg: String) = Toast.makeText(ctx, Translator.lookup(msg), Toast.LENGTH_SHORT).show()

    // Decoding turns the photo the right way up and drops its location. It is kept in memory only.
    val picker = rememberImagePicker { uri ->
        scope.launch(Dispatchers.Main) {
            val b = withContext(Dispatchers.IO) { runCatching { ctx.container.images.decodeScaled(uri, 2000) }.getOrNull() }
            if (b == null) toast("Couldn't open that photo.") else { photo = b; zoom = 1f; panX = 0f; panY = 0f }
        }
    }
    val canUsePhoto = card.kind != ShareCard.Kind.COMPARE
    val quote = if (quoteOn && size != ShareSize.STICKER) ShareQuotes.at(card.quotes, quoteIndex) else null
    fun design(look: ShareLook) = ShareDesign(card, look, size, quote, hidden, photo.takeIf { canUsePhoto }, zoom, panX, panY)

    val pager = rememberPagerState(choices.look(card.kind).ordinal) { ShareLook.entries.size }
    LaunchedEffect(card.kind) { pager.scrollToPage(choices.look(card.kind).ordinal) }
    LaunchedEffect(pager.settledPage) { choices.setLook(card.kind, ShareLook.entries[pager.settledPage]) }

    fun send(target: Target) {
        if (busy) return
        busy = true
        scope.launch(Dispatchers.Main) {
            try {
                exporter.send(design(ShareLook.entries[pager.currentPage]), target, caption)
                if (target == Target.SAVE) toast("Saved to Pictures/FitDecoded")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { toast(friendlyMessage(e)) } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall, color = P.text)
            IconButton(onDismiss) { Icon(Icons.Default.Close, tr("Close"), tint = P.text) }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val previewH = (maxHeight * 0.66f).coerceIn(220.dp, 620.dp)
            Column(Modifier.fillMaxSize().verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (cards.size > 1) ChipRow {
                    cards.forEachIndexed { i, c -> PageChip(c.tab, i == tab) { tab = i; showPrivate = false } }
                }
                Preview(renderer, pager, card, size, photo != null && canUsePhoto, previewH, this@BoxWithConstraints.maxWidth, quote, hidden, ::design) { px, py, z ->
                    zoom = (zoom * z).coerceIn(1f, ShareCardRenderer.MAX_ZOOM); panX += px; panY += py
                }
                ChipRow { ShareSize.entries.forEach { s -> PageChip(s.label, s == size) { size = s; choices.size = s } } }
                if (canUsePhoto) ChipRow {
                    PageAction(if (photo == null) "Use my photo" else "Change photo", Icons.Default.PhotoLibrary) { picker.pickGallery() }
                    if (photo != null) PageAction("Remove photo", Icons.Default.Close) { photo = null }
                }
                if (photo != null && canUsePhoto) Hint("Drag the photo to move it, and pinch to zoom.")
                if (size == ShareSize.STICKER) Hint(if (photo == null) "The sticker has a clear background. Save it and place it on your own photo or reel." else "The sticker is placed on your photo.")

                cards[tab].private?.let { p ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.switchLabel, style = MaterialTheme.typography.titleSmall, color = P.text)
                            Text("Off until you turn it on here.", style = MaterialTheme.typography.bodySmall, color = P.textMuted)
                        }
                        Switch(showPrivate, { showPrivate = it }, Modifier.semantics { contentDescription = Translator.lookup(p.switchLabel) },
                            colors = SwitchDefaults.colors(checkedTrackColor = P.accentFill, checkedThumbColor = P.onAccentFill, uncheckedTrackColor = P.cardRaised, uncheckedThumbColor = P.textMuted, uncheckedBorderColor = P.textFaint))
                    }
                }
                if (size != ShareSize.STICKER) {
                    SectionLabel("On the card")
                    ChipRow {
                        PageChip("Quote", quoteOn) { quoteOn = !quoteOn }
                        if (quoteOn) PageAction("Another quote", Icons.Default.Refresh) { quoteIndex++ }
                        card.stats.forEach { s -> PageChip(s.label.replaceFirstChar(Char::uppercase), s.label !in hidden) { hidden = if (s.label in hidden) hidden - s.label else hidden + s.label } }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Text for the post", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = P.text)
                    if (!editing) TextButton({ editing = true }) { Text("Edit", color = P.accent) }
                    TextButton({
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("FitDecoded", caption))
                        toast("Copied. Paste it into your post.")
                    }) { Text("Copy", color = P.accent) }
                }
                // The field opens on demand, so the keyboard never covers the card by itself.
                if (!editing) Text(caption, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium, color = P.textMuted, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                else OutlinedTextField(
                    caption, { caption = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics { contentDescription = Translator.lookup("Text for the post") },
                    textStyle = MaterialTheme.typography.bodyMedium, shape = RoundedCornerShape(16.dp), maxLines = 8,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = P.text, unfocusedTextColor = P.text, focusedContainerColor = P.card, unfocusedContainerColor = P.card,
                        focusedBorderColor = P.accent, unfocusedBorderColor = P.border, cursorColor = P.accent),
                )
                Hint("Instagram doesn't take the text along, so copy it first.")
                Spacer(Modifier.height(8.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val targets = remember { exporter.targets() }
            targets.forEachIndexed { i, t ->
                TargetButton(t, primary = i == 0, enabled = !busy, Modifier.weight(1f)) { send(t) }
            }
        }
    }
}

/** The three looks side by side. Swipe to choose; with an own photo, dragging moves the photo and the arrows change the look. */
@Composable
private fun Preview(
    renderer: ShareCardRenderer, pager: androidx.compose.foundation.pager.PagerState, card: ShareCard, size: ShareSize, movable: Boolean,
    height: Dp, pageWidth: Dp, quote: String?, hidden: Set<String>, design: (ShareLook) -> ShareDesign, onMove: (Float, Float, Float) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val drawn = if (size == ShareSize.STICKER && movable) ShareSize.POST else size
    val ratio = drawn.w.toFloat() / drawn.h
    val cardW = minOf(height * ratio, pageWidth - 88.dp)
    val shape = RoundedCornerShape(20.dp)
    val move by rememberUpdatedState(onMove)
    HorizontalPager(
        pager, Modifier.fillMaxWidth().height(cardW / ratio), pageSize = PageSize.Fixed(cardW), pageSpacing = 14.dp,
        contentPadding = PaddingValues(horizontal = (pageWidth - cardW) / 2), beyondViewportPageCount = 1, userScrollEnabled = !movable,
    ) { page ->
        val look = ShareLook.entries[page]
        val d = design(look)
        // The last picture stays while the next one is drawn, so nothing flashes.
        var bmp by remember { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(d) { bmp = withContext(Dispatchers.Default) { renderer.render(d, PREVIEW_SCALE) } }
        Box(Modifier.fillMaxSize().clip(shape).background(P.card).border(1.dp, P.text.copy(alpha = 0.18f), shape)) {
            bmp?.let { b ->
                Image(b.asImageBitmap(), "${tr(lookName(card, look))}. ${card.spoken(hidden, quote)}", Modifier.fillMaxSize()
                    .then(if (movable) Modifier.pointerInput(cardW) {
                        val toCard = drawn.w / this.size.width.toFloat()
                        detectTransformGestures { _, pan, z, _ -> move(pan.x * toCard, pan.y * toCard, z) }
                    } else Modifier))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        ShareLook.entries.forEachIndexed { i, l ->
            val on = pager.currentPage == i
            TextButton({ scope.launch { pager.animateScrollToPage(i) } }, Modifier.semantics { selected = on }) {
                Text(lookName(card, l), style = MaterialTheme.typography.labelLarge, color = if (on) P.accent else P.textMuted)
            }
        }
    }
}

/** The first look of a meal is yellow, not dark. */
private fun lookName(card: ShareCard, look: ShareLook) = if (card.kind == ShareCard.Kind.MEAL && look == ShareLook.DARK) "Yellow" else look.label

private const val PREVIEW_SCALE = 0.6f

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = content)

@Composable
private fun PageChip(text: String, on: Boolean, onClick: () -> Unit) =
    Surface(on, onClick, shape = RoundedCornerShape(24.dp), color = if (on) P.text else P.cardRaised, contentColor = if (on) P.onAccentFill else P.text) {
        Text(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }

@Composable
private fun PageAction(text: String, icon: ImageVector, onClick: () -> Unit) =
    OutlinedButton(onClick, border = BorderStroke(1.dp, P.accent), contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.heightIn(min = 44.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = P.accent); Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = P.accent, maxLines = 1)
    }

@Composable
private fun SectionLabel(text: String) = Text(text, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleSmall, color = P.text)

@Composable
private fun Hint(text: String) = Text(text, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = P.textMuted)

@Composable
private fun TargetButton(target: Target, primary: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val icon = when (target) {
        Target.INSTAGRAM -> Icons.Default.PhotoCamera
        Target.WHATSAPP -> Icons.AutoMirrored.Filled.Chat
        Target.MORE -> Icons.Default.Share
        Target.SAVE -> Icons.Default.Download
    }
    Surface(onClick, modifier, enabled, RoundedCornerShape(18.dp), if (primary) P.accentFill else P.cardRaised, if (primary) P.onAccentFill else P.text) {
        Column(Modifier.padding(vertical = 10.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            // Four buttons share the width, so with large system text the word shrinks to fit instead of being cut.
            BasicText(
                tr(target.label), Modifier.height(with(LocalDensity.current) { MaterialTheme.typography.labelMedium.fontSize.toDp() } * 1.4f).wrapContentHeight(), maxLines = 1, softWrap = false,
                style = MaterialTheme.typography.labelMedium.copy(color = LocalContentColor.current, textAlign = TextAlign.Center),
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize, stepSize = 0.5.sp),
            )
        }
    }
}
