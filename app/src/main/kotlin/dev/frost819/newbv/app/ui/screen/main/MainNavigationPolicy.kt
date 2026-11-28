package dev.frost819.newbv.app.ui.screen.main

/** 主页面当前焦点所在区域。 */
internal enum class MainFocusZone {
    LeftDrawer,
    TopNav,
    Content,
}

/** 主页面按下返回键后的分层动作。 */
internal enum class MainBackAction {
    /** 回到当前页顶栏并将列表滚回顶部。 */
    FocusTopNavAndScrollTop,

    /** 回到左侧导航栏当前选中项（无顶栏页面同时滚回顶部）。 */
    FocusLeftDrawer,

    /** 触发双击返回退出提示。 */
    ExitPrompt,
}

/**
 * 解析主页面返回键的分层回退动作。
 *
 * - 内容区（有顶栏）：先回顶栏并滚回顶部；
 * - 内容区（无顶栏，如直播/搜索）：直接回左侧栏（并滚回顶部）；
 * - 顶栏：回左侧栏当前选中项；
 * - 左侧栏：进入双击退出提示。
 */
internal fun resolveMainBackAction(
    focusZone: MainFocusZone,
    hasTopNav: Boolean,
): MainBackAction =
    when (focusZone) {
        MainFocusZone.LeftDrawer -> MainBackAction.ExitPrompt
        MainFocusZone.TopNav -> MainBackAction.FocusLeftDrawer
        MainFocusZone.Content ->
            if (hasTopNav) {
                MainBackAction.FocusTopNavAndScrollTop
            } else {
                MainBackAction.FocusLeftDrawer
            }
    }

/**
 * 计算从侧栏进入内容区时应尝试聚焦的候选焦点 key 列表（按优先级去重）。
 *
 * 优先恢复上次在该页/该 Tab 聚焦过的卡片，其次落焦首张卡片。
 */
internal fun buildContentEntryFocusKeys(
    savedKey: String?,
    expectedPrefix: String?,
    firstItemKey: String?,
): List<String> =
    buildList {
        val validSaved =
            savedKey?.takeIf { key ->
                key.isNotEmpty() && (expectedPrefix == null || key.startsWith(expectedPrefix))
            }
        if (validSaved != null) add(validSaved)
        if (!firstItemKey.isNullOrEmpty() && firstItemKey != validSaved) {
            add(firstItemKey)
        }
    }
