package com.currychawal.ui.navigation

/**
 * The fixed set of destinations. A single screen-graph means navigation is
 * explicit and testable: splash is the entry, welcome runs once, then the
 * three hubs (chat, models, settings) plus history. Opening a saved
 * conversation routes into chat with a concrete chat id.
 */
object Routes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val CHAT = "chat"
    const val CHAT_WITH_ID = "chat/{chatId}"
    const val MODELS = "models"
    const val SETTINGS = "settings"
    const val HISTORY = "history"

    fun chat(chatId: Long) = "chat/$chatId"

    /** Back-stack order used to decide the splash target. */
    const val SPLASH_TARGET = SPLASH
}
