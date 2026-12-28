package com.xixi.todo.nativeapp.ui.liquid.miuix

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop

/** Miuix（prism_ui / FlSpeak 同源）内容层采样源，供玻璃底栏折射整页内容 */
val LocalMiuixContentBackdrop = compositionLocalOf<LayerBackdrop?> { null }

@Composable
fun MiuixBackdropHost(
    state: LayerBackdrop,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.layerBackdrop(state)) { content() }
}
