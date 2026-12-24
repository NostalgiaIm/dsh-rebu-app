/**
 * 文件职责：DeepSeek 原生界面的颜色与 Material 主题。
 *
 * 入口：
 * - DeepSeekTheme() → MainActivity.setContent()
 */

package com.dsh.deepseek.rebu.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/* ========================================================================== */
/* §1 颜色                                                                    */
/* ========================================================================== */

private val DeepSeekDarkColors = darkColorScheme(
    primary = Color(0xFF7697FF),
    onPrimary = Color(0xFFFFFFFF),
    background = Color(0xFF101010),
    onBackground = Color(0xFFF4F4F4),
    surface = Color(0xFF242424),
    onSurface = Color(0xFFF4F4F4),
    surfaceVariant = Color(0xFF303030),
    onSurfaceVariant = Color(0xFFC7C7C7),
)

/* ========================================================================== */
/* §2 主题入口                                                                */
/* ========================================================================== */

/**
 * 应用主题。
 *
 * 当前产品以深色移动端界面为主，但保留系统浅色主题参数，
 * 方便后续设置页开放主题切换而无需重写组件。
 */
@Composable
fun DeepSeekTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) {
        DeepSeekDarkColors
    } else {
        DeepSeekDarkColors
    }

    MaterialTheme(
        colorScheme = colors,
        content = content,
    )
}
