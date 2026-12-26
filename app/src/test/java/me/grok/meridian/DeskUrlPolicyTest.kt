package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import me.grok.meridian.data.DeskUrlPolicy
import org.junit.Test

class DeskUrlPolicyTest {
    @Test
    fun allowsHttpsDeskUrlsOnly() {
        assertThat(DeskUrlPolicy.isHttps("https://dailybriefing-fa.grok.me")).isTrue()
        assertThat(DeskUrlPolicy.isHttps("HTTPS://dailybriefing-fa.grok.me/civil-defense")).isTrue()
        assertThat(DeskUrlPolicy.isHttps("http://dailybriefing-fa.grok.me")).isFalse()
        assertThat(DeskUrlPolicy.isHttps("javascript:alert(1)")).isFalse()
        assertThat(DeskUrlPolicy.isHttps(null)).isFalse()
        assertThat(DeskUrlPolicy.isAllowedResource("data:image/png;base64,aaa")).isTrue()
        assertThat(DeskUrlPolicy.isAllowedResource("http://cdn.example/x.js")).isFalse()
    }
}
