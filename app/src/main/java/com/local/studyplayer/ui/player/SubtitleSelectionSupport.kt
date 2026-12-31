package com.local.studyplayer.ui.player

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.studyplayer.ui.theme.AppColors
import kotlin.math.roundToInt

/**
 * Clipboard proxy that lets our custom "百度翻译" selection action capture the exact
 * selected text synchronously via SelectionContainer's copy hook without overwriting
 * the user's system clipboard.
 */
internal class SelectionCaptureClipboardManager(
    private val delegate: ClipboardManager
) : ClipboardManager by delegate {
    var captureOnly: Boolean = false
    var lastCapturedText: String? = null

    override fun setText(annotatedString: AnnotatedString) {
        lastCapturedText = annotatedString.text
        if (!captureOnly) {
            delegate.setText(annotatedString)
        }
    }
}

/**
 * Custom Compose TextToolbar that suppresses the default system floating menu and drives
 * a floating action bar anchored right above the selected text: 复制 | 全选 | 百度翻译.
 */
internal class SubtitleSelectionToolbar(
    private val clockMs: () -> Long = { SystemClock.uptimeMillis() }
) : TextToolbar {
    var isVisible by mutableStateOf(false)
        private set

    var anchorRect by mutableStateOf(Rect.Zero)
        private set

    var onCopyAction by mutableStateOf<(() -> Unit)?>(null)
        private set

    var onSelectAllAction by mutableStateOf<(() -> Unit)?>(null)
        private set

    private var lastImplicitDismissAtMs: Long = 0L

    override val status: TextToolbarStatus
        get() = if (isVisible) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        lastImplicitDismissAtMs = 0L
        anchorRect = rect
        onCopyAction = onCopyRequested
        onSelectAllAction = onSelectAllRequested
        isVisible = onCopyRequested != null || onSelectAllRequested != null
    }

    override fun hide() {
        if (isVisible) {
            lastImplicitDismissAtMs = clockMs()
        }
        isVisible = false
        onCopyAction = null
        onSelectAllAction = null
    }

    /**
     * Hides the toolbar as a result of an explicit action (Copy, Translate, Play, or Cancel)
     * so a subsequent tap on a subtitle immediately seeks without being treated as a dismiss tap.
     */
    fun hideAfterAction() {
        lastImplicitDismissAtMs = 0L
        isVisible = false
        onCopyAction = null
        onSelectAllAction = null
    }

    /**
     * Returns true if text selection is currently active OR was just dismissed by the same tap
     * gesture (within [windowMs]). Consumes the dismiss marker so the next tap proceeds normally.
     */
    fun consumeSelectionIfActiveOrJustDismissed(windowMs: Long = 350L): Boolean {
        val active = isVisible
        val justDismissed = lastImplicitDismissAtMs > 0L && (clockMs() - lastImplicitDismissAtMs) <= windowMs
        if (active || justDismissed) {
            lastImplicitDismissAtMs = 0L
            return true
        }
        return false
    }
}

/**
 * Computes the local pixel offset to place the selection action bar directly above the selected
 * text ([anchorRectInRoot]), horizontally centered on the selection and clamped within the
 * container bounds. Falls back cleanly below the selection only if there is no room above.
 */
internal fun computeSelectionToolbarOffset(
    anchorRectInRoot: Rect,
    containerOriginInRoot: Offset,
    containerSize: IntSize,
    toolbarSize: IntSize,
    topSafeInsetPx: Int,
    horizontalMarginPx: Int,
    gapAbovePx: Int,
    gapBelowPx: Int
): IntOffset {
    val localLeft = anchorRectInRoot.left - containerOriginInRoot.x
    val localRight = anchorRectInRoot.right - containerOriginInRoot.x
    val localTop = anchorRectInRoot.top - containerOriginInRoot.y
    val localBottom = anchorRectInRoot.bottom - containerOriginInRoot.y

    val hasValidContainer = containerSize.width > 0 && containerSize.height > 0
    val hasValidAnchor = anchorRectInRoot != Rect.Zero

    val minY = topSafeInsetPx + gapAbovePx
    if (!hasValidAnchor) {
        val fallbackX = if (hasValidContainer) {
            ((containerSize.width - toolbarSize.width) / 2).coerceAtLeast(horizontalMarginPx)
        } else {
            horizontalMarginPx
        }
        return IntOffset(fallbackX, minY)
    }

    val centerX = ((localLeft + localRight) / 2f).roundToInt()
    val rawX = centerX - toolbarSize.width / 2
    val clampedX = if (hasValidContainer) {
        val maxX = (containerSize.width - toolbarSize.width - horizontalMarginPx).coerceAtLeast(horizontalMarginPx)
        rawX.coerceIn(horizontalMarginPx, maxX)
    } else {
        rawX.coerceAtLeast(horizontalMarginPx)
    }

    val preferredAboveY = localTop.roundToInt() - toolbarSize.height - gapAbovePx
    val clampedY = if (preferredAboveY >= minY) {
        preferredAboveY
    } else {
        val belowY = localBottom.roundToInt() + gapBelowPx
        if (hasValidContainer) {
            val maxY = (containerSize.height - toolbarSize.height - horizontalMarginPx).coerceAtLeast(minY)
            belowY.coerceIn(minY, maxY)
        } else {
            belowY.coerceAtLeast(minY)
        }
    }

    return IntOffset(clampedX, clampedY)
}

/**
 * Floating action bar anchored directly above the currently selected subtitle text.
 * Displays: 复制 | 全选 | 翻译 | 加入生词.
 */
@Composable
internal fun SubtitleSelectionTopActionBar(
    toolbar: SubtitleSelectionToolbar,
    clipboardProxy: SelectionCaptureClipboardManager,
    containerOriginInRoot: Offset,
    containerSize: IntSize,
    topSafeInsetPx: Int,
    onCopied: () -> Unit,
    onAlreadyAllSelected: () -> Unit,
    onTranslateSelected: (String) -> Unit,
    onAddToVocabSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val horizontalMarginPx = with(density) { 10.dp.roundToPx() }
    val gapAbovePx = with(density) { 10.dp.roundToPx() }
    val gapBelowPx = with(density) { 28.dp.roundToPx() }

    val captureSelectedText: () -> String? = {
        val copy = toolbar.onCopyAction
        if (copy != null) {
            clipboardProxy.captureOnly = true
            clipboardProxy.lastCapturedText = null
            try {
                copy.invoke()
            } finally {
                clipboardProxy.captureOnly = false
            }
            toolbar.hideAfterAction()
            clipboardProxy.lastCapturedText?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
    }

    AnimatedVisibility(
        visible = toolbar.isVisible,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut(),
        modifier = modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val pos = computeSelectionToolbarOffset(
                anchorRectInRoot = toolbar.anchorRect,
                containerOriginInRoot = containerOriginInRoot,
                containerSize = containerSize,
                toolbarSize = IntSize(placeable.width, placeable.height),
                topSafeInsetPx = topSafeInsetPx,
                horizontalMarginPx = horizontalMarginPx,
                gapAbovePx = gapAbovePx,
                gapBelowPx = gapBelowPx
            )
            layout(placeable.width, placeable.height) {
                placeable.place(pos.x, pos.y)
            }
        }
    ) {
        Row(
            modifier = Modifier
                .shadow(elevation = 10.dp, shape = RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xF51D2129))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            SelectionTopActionButton(
                icon = Icons.Rounded.ContentCopy,
                label = "复制",
                tint = Color.White,
                onClick = {
                    val copy = toolbar.onCopyAction
                    if (copy != null) {
                        clipboardProxy.captureOnly = false
                        copy.invoke()
                        toolbar.hideAfterAction()
                        onCopied()
                    }
                }
            )

            SelectionToolbarDivider()

            SelectionTopActionButton(
                icon = Icons.Rounded.SelectAll,
                label = "全选",
                tint = if (toolbar.onSelectAllAction != null) Color.White else Color.White.copy(alpha = 0.55f),
                onClick = {
                    val selectAll = toolbar.onSelectAllAction
                    if (selectAll != null) {
                        selectAll.invoke()
                    } else {
                        onAlreadyAllSelected()
                    }
                }
            )

            SelectionToolbarDivider()

            SelectionTopActionButton(
                icon = Icons.Outlined.Translate,
                label = "翻译",
                tint = AppColors.SubtitleTag,
                emphasizeColor = AppColors.SubtitleTag,
                onClick = {
                    captureSelectedText()?.let(onTranslateSelected)
                }
            )

            SelectionToolbarDivider()

            SelectionTopActionButton(
                icon = Icons.Outlined.BookmarkAdd,
                label = "加入生词",
                tint = AppColors.Accent,
                emphasizeColor = AppColors.Accent,
                onClick = {
                    captureSelectedText()?.let(onAddToVocabSelected)
                }
            )
        }
    }
}

@Composable
private fun SelectionToolbarDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(16.dp)
            .background(Color.White.copy(alpha = 0.16f))
    )
}

@Composable
private fun SelectionTopActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    emphasizeColor: Color? = null,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(emphasizeColor?.copy(alpha = 0.16f) ?: Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 12.sp,
            fontWeight = if (emphasizeColor != null) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
