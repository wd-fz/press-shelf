// SPDX-License-Identifier: GPL-3.0-only
// Adapted for PressShelf on 2026-12-22 from KernelSU Manager, dc48a9d7.
// See licenses/KernelSU.txt for source paths, credits and changes.

package org.wd_fz.pressshelf.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
internal fun Modifier.overScrollTopAppBar(scrollBehavior: ScrollBehavior): Modifier {
    val state = scrollBehavior.state
    val onOffsetChanged: (Float) -> Unit = remember(state) { { state.overscrollOffset = it } }
    return overScrollVertical(onOffsetChanged = onOffsetChanged)
}
