package tr.tubitak.tagent.core.agent

import tr.tubitak.tagent.core.safety.SensitiveApps

/** Tarayıcıda açık sitenin adresi: banka ve ödeme sitelerinde, uygulamalarında olduğu gibi işlem yapılmaz. */
object WebGuard {
    private val BROWSERS = listOf(
        "com.android.chrome", "com.chrome.", "org.mozilla.", "com.sec.android.app.sbrowser", "com.opera.", "com.microsoft.emmx", "com.brave.",
        "com.android.browser", "com.mi.globalbrowser", "com.huawei.browser", "com.yandex.browser", "com.vivaldi.", "com.duckduckgo.",
    )
    private val ADDRESS_IDS = listOf("url_bar", "location_bar_edit_text", "mozac_browser_toolbar_url_view", "url_field", "omnibarTextInput", "bro_omnibar_address_title_text", "url")

    fun isBrowser(packageName: String?): Boolean = packageName != null && BROWSERS.any { if (it.endsWith(".")) packageName.startsWith(it) else packageName == it }

    fun isAddressBar(e: UiElement?): Boolean = e?.viewId?.substringAfter(":id/", "") in ADDRESS_IDS

    /** Adres çubuğundaki alan adı; çubuk ekranda yoksa ya da adres yazmıyorsa `null`. */
    fun host(obs: ScreenObservation): String? {
        if (!isBrowser(obs.packageName)) return null
        val bar = obs.elements.firstOrNull { isAddressBar(it) } ?: return null
        return Regex("^(?:https?://)?([^/?#\\s:]+\\.[^/?#\\s:]+)").find(bar.text.trim().lowercase())?.groupValues?.get(1)
    }

    fun isSensitive(host: String?): Boolean = SensitiveApps.isSensitiveSite(host)
}
