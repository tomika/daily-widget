package com.tomika.dailywidget

/** Addresses of websites as people type them, with or without https:// in front. */
object WebAddress {
    // The host needs a dot and may not hide a user name; other schemes such as javascript: or intent: do not match.
    private val PATTERN = Regex("""(https?://)?((?:[^\s/?#:@.]+\.)+[^\s/?#:@.]{2,}(?::\d{1,5})?)([/?#]\S*)?""", RegexOption.IGNORE_CASE)

    fun valid(typed: String) = typed.isBlank() || url(typed) != null

    /** Null for anything but a web address. */
    fun url(typed: String): String? = PATTERN.matchEntire(typed.trim())?.destructured?.let { (scheme, host, path) ->
        scheme.lowercase().ifEmpty { "https://" } + host + path
    }

    /** Short enough to read out. */
    fun host(url: String) = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').removePrefix("www.")
}
