package com.bodymist.openbudgetbook.feature.settings

import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class AppInfoDocumentTest {
    @Test fun opensDocumentInExternalBrowser() {
        var opened: Intent? = null
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun startActivity(intent: Intent) { opened = intent }
        }
        val url = "https://github.com/bodyMist/OpenBudgetBook/blob/main/PRIVACY.md"
        openAppInfoDocument(context, url)
        assertEquals(Intent.ACTION_VIEW, opened?.action)
        assertEquals(url, opened?.dataString)
    }

    @Test fun missingBrowserShowsMessage() {
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun startActivity(intent: Intent) { throw ActivityNotFoundException() }
        }
        openAppInfoDocument(context, "https://github.com/bodyMist/OpenBudgetBook")
        assertEquals("문서를 열 수 있는 브라우저가 없습니다.", ShadowToast.getTextOfLatestToast())
    }
}
