package com.ultimatevr.android.data

data class WebPlatformItem(
    val id: String,
    val name: String,
    val url: String,
    val category: String
)

object SocialCatalog {
    val platforms = listOf(
        WebPlatformItem("youtube", "YouTube", "https://www.youtube.com", "Video"),
        WebPlatformItem("whatsapp", "WhatsApp Web", "https://web.whatsapp.com", "Messaging"),
        WebPlatformItem("telegram", "Telegram Web", "https://web.telegram.org/k/", "Messaging"),
        WebPlatformItem("discord", "Discord Web", "https://discord.com/app", "Community"),
        WebPlatformItem("x", "X (Twitter)", "https://x.com", "Social"),
        WebPlatformItem("instagram", "Instagram", "https://www.instagram.com", "Social"),
        WebPlatformItem("facebook", "Facebook", "https://www.facebook.com", "Social"),
        WebPlatformItem("tiktok", "TikTok", "https://www.tiktok.com", "Video"),
        WebPlatformItem("snapchat", "Snapchat Web", "https://web.snapchat.com", "Social"),
        WebPlatformItem("reddit", "Reddit", "https://www.reddit.com", "Community"),
        WebPlatformItem("twitch", "Twitch", "https://www.twitch.tv", "Video"),
        WebPlatformItem("pinterest", "Pinterest", "https://www.pinterest.com", "Media"),
        WebPlatformItem("linkedin", "LinkedIn", "https://www.linkedin.com", "Professional")
    )
}
