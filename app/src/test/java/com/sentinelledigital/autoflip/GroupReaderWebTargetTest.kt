package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.GroupReaderEngine
import com.sentinelledigital.autoflip.domain.engine.GroupReaderEngine.WebTarget
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupReaderWebTargetTest {
    @Test
    fun webLinksLoad() {
        assertEquals(WebTarget.Load, GroupReaderEngine.webTarget("https://m.facebook.com/share/p/abc/"))
    }

    @Test
    fun facebookAppPostLinkIsIgnoredSoTheWebPageStays() {
        val link = "fb://native_post/UzpfSTYxNTkyNjgxMjUwMzQwOlZLOjIy?wtsid=wt_06hd4oU7uaTxK7kqB"
        assertEquals(WebTarget.Ignore, GroupReaderEngine.webTarget(link))
    }

    @Test
    fun facebookAppLinksWithAnIdOpenTheWebPage() {
        assertEquals(WebTarget.Open("https://m.facebook.com/groups/123456"), GroupReaderEngine.webTarget("fb://group/123456"))
        assertEquals(
            WebTarget.Open("https://m.facebook.com/marketplace/item/987/"),
            GroupReaderEngine.webTarget("fb://marketplace_item/987?ref=x")
        )
    }

    @Test
    fun intentLinksUseTheirBrowserFallback() {
        val intent = "intent://post/1#Intent;scheme=fb;package=com.facebook.katana;" +
            "S.browser_fallback_url=https%3A%2F%2Fm.facebook.com%2Fstory.php%3Fid%3D1;end"
        assertEquals(WebTarget.Open("https://m.facebook.com/story.php?id=1"), GroupReaderEngine.webTarget(intent))
        assertEquals(WebTarget.Ignore, GroupReaderEngine.webTarget("intent://x#Intent;scheme=fb;end"))
        assertEquals(WebTarget.Ignore, GroupReaderEngine.webTarget("tg://resolve?domain=abc"))
    }
}
