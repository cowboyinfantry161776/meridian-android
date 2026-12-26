package me.grok.meridian.data

object DeskUrlPolicy {
    fun isHttps(url: String?): Boolean {
        val value = url?.trim().orEmpty()
        return value.startsWith("https://", ignoreCase = true)
    }

    fun isAllowedResource(url: String?): Boolean {
        val value = url?.trim().orEmpty()
        if (value.isEmpty() || value == "about:blank") return true
        return isHttps(value) ||
            value.startsWith("data:", ignoreCase = true) ||
            value.startsWith("blob:", ignoreCase = true)
    }
}
