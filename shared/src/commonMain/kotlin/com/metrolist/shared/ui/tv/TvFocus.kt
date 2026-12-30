package com.metrolist.shared.ui.tv

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.carousel.CarouselItemDrawInfo
import androidx.compose.material3.carousel.CarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.metrolist.shared.ui.LocalIsTv
import com.metrolist.shared.ui.components.focusOutline
import com.metrolist.shared.ui.theme.contrastRatio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * Marks the focused control for keyboards and remotes.
 *
 * On TV, Material controls and clickables already draw a focus ring through their indication, so only focus targets
 * without one, or whose ring needs another shape, set [outlined].
 */
@Composable
fun Modifier.tvFocusHighlight(
    shape: Shape = RoundedCornerShape(12.dp),
    scale: Float = 1f,
    bringIntoView: Boolean = true,
    borderWidth: Dp = 3.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    outlined: Boolean = false,
): Modifier {
    if (!LocalIsTv.current) return focusOutline(shape, color, borderWidth)

    var isFocused by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    return this
        .then(if (bringIntoView) Modifier.bringIntoViewRequester(bringIntoViewRequester) else Modifier)
        .onFocusChanged { state ->
            isFocused = state.isFocused
            if (state.isFocused && bringIntoView) {
                scope.launch { bringIntoViewRequester.bringIntoView() }
            }
        }.zIndex(if (isFocused) 1f else 0f)
        .scale(if (isFocused) scale else 1f)
        .then(if (outlined) Modifier.focusOutline(shape, color, borderWidth).clip(shape) else Modifier)
}

/** Scrolls a carousel item that takes focus while masked at the edge, so it and its focus ring show in full. */
@Composable
fun Modifier.tvCarouselItem(
    state: CarouselState,
    index: Int,
    info: CarouselItemDrawInfo,
): Modifier {
    if (!LocalIsTv.current) return this
    val scope = rememberCoroutineScope()
    return onFocusChanged {
        if (it.hasFocus && info.size < info.maxSize - 1f) scope.launch { state.animateScrollToItem(index) }
    }
}

/** Scrolls all of a header into view when a button inside it takes focus, so its artwork and title show with the button. */
@Composable
fun Modifier.tvRevealWhole(): Modifier = if (LocalIsTv.current) this then RevealWholeElement else this

private data object RevealWholeElement : ModifierNodeElement<RevealWholeNode>() {
    override fun create() = RevealWholeNode()

    override fun update(node: RevealWholeNode) = Unit
}

private class RevealWholeNode :
    Modifier.Node(),
    BringIntoViewModifierNode {
    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) = bringIntoView()
}

/** Requests focus once the target is composed and laid out, giving up after a second. */
suspend fun FocusRequester.requestFocusWhenReady(): Boolean = retryFocus { requestFocus() }

/** Returns focus to the child remembered by [FocusRequester.saveFocusedChild] once it is composed again. */
suspend fun FocusRequester.restoreFocusWhenReady(): Boolean = retryFocus { restoreFocusedChild() }

private suspend fun retryFocus(focus: () -> Boolean): Boolean =
    withTimeoutOrNull(1.seconds) {
        do {
            withFrameNanos { }
        } while (!runCatching(focus).getOrDefault(false))
        true
    } ?: false

@Composable
fun RequestTvFocus(
    focusRequester: FocusRequester,
    enabled: Boolean = true,
) {
    val isTv = LocalIsTv.current
    var focusRequested by remember(isTv, focusRequester) { mutableStateOf(false) }
    LaunchedEffect(isTv, enabled, focusRequester) {
        if (isTv && enabled && !focusRequested) {
            withFrameNanos { }
            focusRequested = runCatching { focusRequester.requestFocus() }.getOrDefault(false)
        }
    }
}

/** Whether the platform generated this key press because the key is being held. */
internal expect val KeyEvent.isHeldRepeat: Boolean

private val KeyEvent.isActivationKey: Boolean
    get() = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

/**
 * Long-pressing OK opens menus while the key is still held. Its repeats and release belong to that long press,
 * so they must not activate the menu's first item; a fresh press inside the menu works normally.
 */
@Composable
fun Modifier.ignoreHeldActivationRelease(): Modifier {
    val pressStarted = remember { BooleanArray(1) }
    return onPreviewKeyEvent { event ->
        if (!event.isActivationKey) return@onPreviewKeyEvent false
        when (event.type) {
            KeyEventType.KeyDown -> {
                if (!event.isHeldRepeat) pressStarted[0] = true
                !pressStarted[0]
            }

            KeyEventType.KeyUp -> {
                !pressStarted[0]
            }

            else -> {
                false
            }
        }
    }
}

/** Runs [onLongPress] when OK is held, for controls whose long press is otherwise a touch gesture. */
@Composable
fun Modifier.tvLongPress(onLongPress: () -> Unit): Modifier {
    if (!LocalIsTv.current) return this
    val held = remember { BooleanArray(1) }
    return onPreviewKeyEvent { event ->
        if (!event.isActivationKey) return@onPreviewKeyEvent false
        if (event.type == KeyEventType.KeyDown && event.isHeldRepeat) {
            if (!held[0]) onLongPress()
            held[0] = true
            true
        } else {
            // Swallow the release too, so the hold does not also count as a click.
            held[0].also { held[0] = false }
        }
    }
}

/**
 * Keeps the on-screen keyboard closed on TV until OK is pressed on the field, so passing over it does not trap the
 * arrows. [content] must apply the given modifier to the text field itself.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvKeyboardOnPress(content: @Composable (Modifier) -> Unit) {
    if (!LocalIsTv.current) {
        content(Modifier)
        return
    }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val keyboardRequested = remember { MutableStateFlow(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    InterceptPlatformTextInput(
        interceptor = { request, nextHandler ->
            keyboardRequested.first { it }
            nextHandler.startInputMethod(request)
        },
    ) {
        content(
            Modifier
                .onFocusChanged {
                    fieldFocused = it.isFocused
                    if (!it.isFocused) keyboardRequested.value = false
                }.onPreviewKeyEvent { event ->
                    when {
                        !fieldFocused -> {
                            false
                        }

                        event.isActivationKey -> {
                            if (event.type == KeyEventType.KeyUp) {
                                keyboardRequested.value = true
                                keyboardController?.show()
                            }
                            true
                        }

                        // The Material field also moves on key up, so the press that entered it from above would leave it again.
                        event.key == Key.DirectionDown -> {
                            if (event.type == KeyEventType.KeyDown) {
                                val _ = focusManager.moveFocus(FocusDirection.Down)
                            }
                            true
                        }

                        else -> {
                            false
                        }
                    }
                },
        )
    }
}

/** Remote key handling shared by every dialog, menu and sheet window. */
@Composable
internal fun Modifier.tvPopupKeys(): Modifier = if (LocalIsTv.current) ignoreHeldActivationRelease().tvNestedFocusEntry() else this

/**
 * Lets the forward arrow reach buttons nested inside a focused clickable row, and keeps focus on a row while OK is held.
 *
 * Compose only searches siblings for arrow keys, and rows consume the center key that would otherwise enter them.
 * Unhandled center repeats would also enter the row, so a long press would leave focus on a nested button.
 * Apply once per window, around its content, so siblings keep priority over nested controls.
 */
@Composable
fun Modifier.tvNestedFocusEntry(): Modifier = if (LocalIsTv.current) this then NestedFocusEntryElement else this

private data object NestedFocusEntryElement : ModifierNodeElement<NestedFocusEntryNode>() {
    override fun create() = NestedFocusEntryNode()

    override fun update(node: NestedFocusEntryNode) = Unit
}

/** Reads its locals when a key arrives: dialog modifiers are built in the window behind the dialog and would keep its focus manager. */
private class NestedFocusEntryNode :
    Modifier.Node(),
    KeyInputModifierNode,
    CompositionLocalConsumerModifierNode {
    override fun onPreKeyEvent(event: KeyEvent): Boolean = false

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        if (event.isActivationKey) return event.isHeldRepeat
        val isRtl = currentValueOf(LocalLayoutDirection) == LayoutDirection.Rtl
        if (event.key != if (isRtl) Key.DirectionLeft else Key.DirectionRight) return false
        val focusManager = currentValueOf(LocalFocusManager)
        return focusManager.moveFocus(if (isRtl) FocusDirection.Left else FocusDirection.Right) ||
            focusManager.moveFocus(FocusDirection.Enter)
    }
}

/**
 * Scrolls text that has nothing to focus with up and down, wherever focus is inside this node.
 * At the edges the keys move focus again, except for down while [hasControlsBelow] is false.
 */
@Composable
fun Modifier.tvScrollKeys(
    scrollState: ScrollState,
    hasControlsBelow: Boolean,
    scrollStep: Dp = 180.dp,
): Modifier {
    if (!LocalIsTv.current) return this
    val scope = rememberCoroutineScope()
    val scrollStepPx = with(LocalDensity.current) { scrollStep.toPx() }
    return onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val delta =
            when (event.key) {
                Key.DirectionDown -> scrollStepPx
                Key.DirectionUp -> -scrollStepPx
                else -> return@onPreviewKeyEvent false
            }
        val target = (scrollState.value + delta).toInt().coerceIn(0, scrollState.maxValue)
        if (target == scrollState.value) return@onPreviewKeyEvent delta > 0 && !hasControlsBelow
        scope.launch { scrollState.animateScrollTo(target) }
        true
    }
}

/** Keeps a card's caption clear of the focus ring, which is drawn inside the card's edges. */
@Composable
fun Modifier.tvCaptionInset(): Modifier = if (LocalIsTv.current) padding(horizontal = 8.dp) else this

/** Lets a scroll container hand focus back to the item that last had it, so Back returns to the opened item. */
@Composable
fun Modifier.tvFocusRestorer(): Modifier = if (LocalIsTv.current) focusRestorer() else this

/**
 * Lets the D-pad reach the buttons inside a clickable row. Focus search skips the children of the focused item, so
 * without this the row's own menu button is out of reach. Goes before the row's clickable.
 */
@Composable
fun Modifier.tvRowActions(): Modifier {
    if (!LocalIsTv.current) return this
    val focusManager = LocalFocusManager.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val inwardKey = if (isLtr) Key.DirectionRight else Key.DirectionLeft
    val outwardKey = if (isLtr) Key.DirectionLeft else Key.DirectionRight
    val outward = if (isLtr) FocusDirection.Left else FocusDirection.Right
    var rowFocused by remember { mutableStateOf(false) }
    return onFocusChanged { rowFocused = it.isFocused }
        .onKeyEvent { event ->
            when {
                event.type != KeyEventType.KeyDown -> {
                    false
                }

                // A held OK repeats after the long press. Unhandled, it would move focus into the row's buttons.
                event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter -> {
                    rowFocused
                }

                event.key == inwardKey -> {
                    rowFocused && focusManager.moveFocus(FocusDirection.Enter)
                }

                event.key == outwardKey -> {
                    !rowFocused && (focusManager.moveFocus(outward) || focusManager.moveFocus(FocusDirection.Exit))
                }

                else -> {
                    false
                }
            }
        }
        // The first button steps back to its row, not to whatever is beside the row.
        .focusProperties { onExit = { if (requestedFocusDirection == outward) cancelFocusChange() } }
}

/**
 * Moves Up from a floating button to the list it floats over. Focus search only considers what is entirely above the
 * button, so it would skip the list for the navigation rail or the top bar.
 */
@Composable
fun Modifier.tvFloatingButton(): Modifier {
    if (!LocalIsTv.current) return this
    val focusManager = LocalFocusManager.current
    return onKeyEvent { event ->
        event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp && focusManager.moveFocus(FocusDirection.Previous)
    }
}

/** Fills the background of a focused text link: a line of text has no room for a focus ring. */
fun Modifier.tvLinkHighlight(
    focused: Boolean,
    color: Color,
): Modifier =
    drawBehind {
        if (focused) {
            val outset = 3.dp.toPx()
            drawRoundRect(
                color,
                topLeft = Offset(-outset, 0f),
                size = Size(size.width + outset * 2, size.height),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
        }
    }

/** A text color that reads on top of [highlight], the fill of [tvLinkHighlight]. */
@Composable
fun tvLinkContentColor(highlight: Color): Color {
    val colors = MaterialTheme.colorScheme
    return if (contrastRatio(highlight, colors.surface) > contrastRatio(highlight, colors.onSurface)) colors.surface else colors.onSurface
}

/** Makes text selectable, except on TV, where selecting needs a pointer and the container is an invisible remote stop. */
@Composable
fun PointerSelectionContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (LocalIsTv.current) Box(modifier) { content() } else SelectionContainer(modifier, content)
}

/** Makes scrollable text one remote stop: the D-pad scrolls it, then moves focus on once it reaches an edge. */
@Composable
fun Modifier.tvScrollFocus(
    vertical: ScrollState,
    horizontal: ScrollState? = null,
    shape: Shape = RoundedCornerShape(12.dp),
    scrollStep: Dp = 180.dp,
): Modifier {
    if (!LocalIsTv.current) return this
    val scope = rememberCoroutineScope()
    var isFocused by remember { mutableStateOf(false) }
    val scrollStepPx = with(LocalDensity.current) { scrollStep.toPx() }
    return tvFocusHighlight(shape = shape, bringIntoView = false, outlined = true)
        .onFocusChanged { isFocused = it.isFocused }
        .onPreviewKeyEvent { event ->
            if (!isFocused || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val (scrollState, delta) =
                when (event.key) {
                    Key.DirectionDown -> vertical to scrollStepPx
                    Key.DirectionUp -> vertical to -scrollStepPx
                    Key.DirectionRight -> horizontal to scrollStepPx
                    Key.DirectionLeft -> horizontal to -scrollStepPx
                    else -> return@onPreviewKeyEvent false
                }
            if (scrollState == null) return@onPreviewKeyEvent false
            val target = (scrollState.value + delta).toInt().coerceIn(0, scrollState.maxValue)
            if (target == scrollState.value) return@onPreviewKeyEvent false
            scope.launch { scrollState.animateScrollTo(target) }
            true
        }.focusable()
}
