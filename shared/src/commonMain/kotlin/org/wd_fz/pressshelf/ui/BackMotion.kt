package org.wd_fz.pressshelf.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.wd_fz.pressshelf.Workspace

internal val LocalBackMotion = staticCompositionLocalOf<BackMotion> { error("Missing navigation") }
internal val LocalBackPreview = staticCompositionLocalOf { false }

/** One motion per destination. Disposing the destination cancels any pending pop. */
@Stable
class BackMotion internal constructor(
    private val shelf: Workspace,
    private val scope: CoroutineScope,
    private val wide: Boolean,
) {
    private var progress by mutableFloatStateOf(0f)
    private var direction by mutableFloatStateOf(1f)
    private var settling: Job? = null
    private var committing = false
    internal val visible by derivedStateOf { progress > 0f }

    fun drag(fraction: Float, fromRight: Boolean = false) {
        if (committing || wide) return
        settling?.cancel()
        direction = if (fromRight) -1f else 1f
        progress = fraction.coerceIn(0f, 1f)
    }

    fun cancel() = settle(false)
    fun back() = settle(true)

    private fun settle(commit: Boolean) {
        if (committing || !shelf.canGoBack) return
        if (wide) {
            if (commit) shelf.back()
            return
        }
        settling?.cancel()
        committing = commit
        settling = scope.launch {
            val target = if (commit) 1f else 0f
            if (progress != target) {
                animate(progress, target, animationSpec = tween(if (commit) 220 else 160, easing = FastOutSlowInEasing)) { value, _ ->
                    progress = value
                }
            }
            if (commit) {
                // Keep the preview in place during autosave. Restore the editor if saving fails.
                shelf.back()?.join()
                if (shelf.dirty) {
                    committing = false
                    cancel()
                }
            } else direction = 1f
        }
    }

    internal fun foreground() = Modifier.graphicsLayer {
        translationX = direction * size.width * progress
    }

    internal fun background() = Modifier.graphicsLayer {
        translationX = -direction * size.width * 0.16f * (1f - progress)
        alpha = 0.8f + 0.2f * progress
    }
}
