package com.meapet.mobile.viewmodel

import com.meapet.mobile.live2d.DeskBuddyIdleActivity

/**
 * 聊天事件——ViewModel 接收的用户操作。
 */
sealed interface ChatEvent {
    /** 发送消息。 */
    data class SendMessage(val content: String) : ChatEvent

    /** 更新输入框文本。 */
    data class UpdateInput(val text: String) : ChatEvent

    /** 清除对话历史。 */
    data object ClearConversation : ChatEvent

    /** 清除记忆。 */
    data object ClearMemory : ChatEvent

    /** 打开记忆查看对话框。 */
    data object ShowMemories : ChatEvent

    /** 关闭记忆查看对话框。 */
    data object DismissMemories : ChatEvent

    /** 删除单条记忆。 */
    data class DeleteMemory(val id: String) : ChatEvent

    /** 重新发送上一条消息（失败后重试）。 */
    data object RetryLastMessage : ChatEvent

    /** 清除错误。 */
    data object DismissError : ChatEvent

    /** 启动静默检测更新提示已展示。 */
    data object DismissUpdateNotice : ChatEvent

    /** 关闭角色头顶对话气泡。 */
    data object DismissCharacterBubble : ChatEvent

    // ── Desk Buddy Companion ──
    data object ToggleDeskBuddyClock : ChatEvent
    data object CycleDeskBuddyStyle : ChatEvent
    data object ToggleDeskBuddyAutoSwitch : ChatEvent
    data object ToggleDeskBuddyFocus : ChatEvent
    data object ResetDeskBuddyFocus : ChatEvent
    data object TickDeskBuddyFocus : ChatEvent
    data class TriggerAlitaCheckIn(val manual: Boolean = true) : ChatEvent
    data object SwitchDeskBuddyAndAlita : ChatEvent
    data class SetDeskBuddyMicActive(val active: Boolean) : ChatEvent
    data object TriggerDeskBuddyBriefing : ChatEvent
    data object TriggerMicWakeReaction : ChatEvent
    data class CycleDeskBuddyActivity(val activity: DeskBuddyIdleActivity? = null) : ChatEvent
    data object OpenRemindersDialog : ChatEvent
    data object DismissRemindersDialog : ChatEvent
    data class AddQuickReminder(val title: String, val timeHm: String) : ChatEvent
    data class ToggleQuickReminder(val id: String) : ChatEvent
    data class DeleteQuickReminder(val id: String) : ChatEvent
    data object RefreshWeatherAndReminders : ChatEvent
    data object CycleDeskBuddyOledColor : ChatEvent
    data object CycleDeskBuddyAccessory : ChatEvent
    data object ToggleDeskBuddyGuard : ChatEvent
    data object ToggleDeskBuddyBeatVisualizer : ChatEvent
    data class TriggerWellnessCheck(val isHydration: Boolean? = null) : ChatEvent
}

