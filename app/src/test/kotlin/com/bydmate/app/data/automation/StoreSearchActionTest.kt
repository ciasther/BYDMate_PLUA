package com.bydmate.app.data.automation

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class StoreSearchActionTest {

    private fun queryOf(query: String): String? = Uri.parse(StoreSearchAction.uri(query)).getQueryParameter("q")

    @Test fun `uri is a market search for apps`() {
        val uri = Uri.parse(StoreSearchAction.uri("waze"))
        assertEquals("market", uri.scheme)
        assertEquals("search", uri.host)
        assertEquals("waze", uri.getQueryParameter("q"))
        assertEquals("apps", uri.getQueryParameter("c"))
    }

    @Test fun `special characters cannot break out of the q parameter`() {
        for (q in listOf("a&b", "a#b", "a b", "a?q=evil", "a=b&c=apps&x=1", "100%", "a+b", "Спотіфай", "łódź", "a/b\\c", "\"x\"")) {
            assertEquals(q, queryOf(q))
            assertEquals("apps", Uri.parse(StoreSearchAction.uri(q)).getQueryParameter("c"))
            assertNull(Uri.parse(StoreSearchAction.uri(q)).fragment)
        }
    }

    @Test fun `a very long query still round trips`() {
        val q = "x".repeat(5000)
        assertEquals(q, queryOf(q))
    }

    @Test fun `intent uses Aurora when it is installed`() {
        val seen = mutableListOf<String>()
        val i = StoreSearchAction.intent("waze") { seen += it; it == StoreSearchAction.AURORA_PACKAGE }
        assertEquals(listOf(StoreSearchAction.AURORA_PACKAGE), seen)
        assertEquals(Intent.ACTION_VIEW, i.action)
        assertEquals(StoreSearchAction.AURORA_PACKAGE, i.`package`)
        assertEquals(StoreSearchAction.uri("waze"), i.dataString)
        assertTrue(i.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test fun `intent without Aurora targets no package so any market handler can answer`() {
        val i = StoreSearchAction.intent("waze") { false }
        assertNull(i.`package`)
        assertEquals(StoreSearchAction.uri("waze"), i.dataString)
        assertTrue(i.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test fun `another installed package is not mistaken for Aurora`() {
        val i = StoreSearchAction.intent("waze") { it == "com.android.vending" }
        assertNull(i.`package`)
    }
}
