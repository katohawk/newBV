package dev.frost819.newbv.core.theme

import androidx.compose.ui.graphics.Color

/**
 * new BV 品牌色板。
 *
 * 以哔哩哔哩粉为主色，深浅主题分别使用独立的文字和容器色。
 */
object BVColors {
    /** 深色主题的交互强调色，来自哔哩哔哩官方小程序配色。 */
    val Primary = Color(0xFFFB7299)

    /** 浅色主题的交互强调色。 */
    val PrimaryStrong = Color(0xFFA92B54)

    /** 浅色主题的选中容器。 */
    val PrimaryLight = Color(0xFFFFDCE7)

    /** 深色主题的粉色按钮文字及选中容器。 */
    val DarkOnPrimary = Color(0xFF280B17)
    val DarkPrimaryContainer = Color(0xFF633044)
    val DarkOnPrimaryContainer = Color(0xFFFFE1EA)

    /** 次要交互沿用较柔和的玫瑰色。 */
    val Secondary = Color(0xFFE7A2B6)
    val SecondaryStrong = Color(0xFF873D55)

    /** 黄色，用于投币/警告。 */
    val Yellow = Color(0xFFC49B5C)

    /** 绿色，用于成功状态。 */
    val Green = Color(0xFF70A684)

    /** 浅色背景上的成功文字。 */
    val GreenStrong = Color(0xFF306347)

    /** 红色，用于错误/直播。 */
    val Red = Color(0xFFC87878)

    /*
     * 播放器进度条配色。
     *
     * 进度条直接压在视频画面上，且播放器固定深色主题，故用固定色而非半透明白：
     * 半透明白会随画面亮度变化，亮画面上「未缓冲」的视觉亮度会反超「已播放」段。
     * 三色相对亮度约 0.41 / 0.25 / 0.08，靠明度阶梯 + 色相双重区分。
     */

    /** 已播放段：在哔哩哔哩粉同色相上提亮，保证黑底与亮画面上都清晰且与已缓冲段区分明显。 */
    val PlayerSeekActive = Color(0xFFFF8DB0)

    /** 已缓冲段：中性中灰，明显亮于未缓冲轨道。 */
    val PlayerSeekBuffered = Color(0xFF8A8A8A)

    /** 未缓冲轨道：中性暗灰，暗画面下仍有轮廓、亮画面下不会喧宾夺主。 */
    val PlayerSeekInactive = Color(0xFF4F4F4F)

    /** 深色主题中性色。 */
    val DarkBackground = Color(0xFF171717)
    val DarkSurface = Color(0xFF222222)
    val DarkSurfaceVariant = Color(0xFF303030)
    val DarkOnBackground = Color(0xFFF2F2F2)
    val DarkOnSurface = Color(0xFFF2F2F2)
    val DarkOnSurfaceVariant = Color(0xFFB8B8B8)
    val DarkBorder = Primary

    /** 浅色主题中性色。 */
    val LightBackground = Color(0xFFFFFBFC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFF7E9EE)
    val LightOnBackground = Color(0xFF271A20)
    val LightOnSurface = Color(0xFF271A20)
    val LightOnSurfaceVariant = Color(0xFF66545D)
    val LightBorder = PrimaryStrong
}
