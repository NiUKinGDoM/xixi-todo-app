// Adapted from Kyant0/AndroidLiquidGlass — https://github.com/Kyant0/AndroidLiquidGlass (Apache 2.0).
// Mirrored from compose-miuix-ui example and KernelSU.

package com.xixi.todo.nativeapp.ui.liquid.miuix

import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import top.yukonga.miuix.kmp.blur.colorControls

/**
 * 背景增艳。saturation 默认 1.5（Kyant 示例值），
 * FlSpeak `LiquidGlassStyle.pill` 为 2.1（浅色）/ 1.925（深色）。
 */
fun BackdropEffectScope.vibrancy(saturation: Float = 1.5f) {
    colorControls(
        brightness = 0f,
        contrast = 1f,
        saturation = saturation,
    )
}
