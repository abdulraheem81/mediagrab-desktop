package com.transcode.app

/** Pulls the first http(s) link out of whatever text was shared or pasted. */
object Links {
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    fun extract(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = urlRegex.find(text)?.value ?: return null
        return match.trimEnd('.', ',', ')', ']', '!', '?', ';')
    }

    /** Best-effort friendly site name for a URL, before yt-dlp has looked at it. */
    fun siteName(url: String): String {
        val host = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("").lowercase()
        return when {
            "youtu" in host -> "YouTube"
            "facebook" in host || "fb.watch" in host || "fb.com" in host -> "Facebook"
            "instagram" in host -> "Instagram"
            "tiktok" in host -> "TikTok"
            "twitter" in host || host == "x.com" || host.endsWith(".x.com") -> "X / Twitter"
            "reddit" in host || "redd.it" in host -> "Reddit"
            "vimeo" in host -> "Vimeo"
            "soundcloud" in host -> "SoundCloud"
            "twitch" in host -> "Twitch"
            "dailymotion" in host || "dai.ly" in host -> "Dailymotion"
            "pinterest" in host || "pin.it" in host -> "Pinterest"
            "threads" in host -> "Threads"
            "linkedin" in host -> "LinkedIn"
            "snapchat" in host -> "Snapchat"
            "bilibili" in host -> "Bilibili"
            else -> host.removePrefix("www.").removePrefix("m.").ifEmpty { "Link" }
        }
    }
}
