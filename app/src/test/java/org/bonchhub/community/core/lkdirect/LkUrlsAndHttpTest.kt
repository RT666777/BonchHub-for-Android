package org.bonchhub.community.core.lkdirect

import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LkUrlsAndHttpTest {
    @Test
    fun `links resolve as Python's urljoin resolves them, characters untouched`() {
        val base = "https://lk.sut.ru/cabinet/"
        val starosta = LkPageParsers.STAROSTA_FILES_URL
        val cases = listOf(
            Triple(base, "files/Лекция 1.pdf", "https://lk.sut.ru/cabinet/files/Лекция 1.pdf"),
            Triple(base, "/cabinet/ini/x.pdf", "https://lk.sut.ru/cabinet/ini/x.pdf"),
            Triple(base, "../x.pdf", "https://lk.sut.ru/x.pdf"),
            Triple(base, "?a=1", "https://lk.sut.ru/cabinet/?a=1"),
            Triple(base, "//cdn.example/x", "https://cdn.example/x"),
            Triple(base, "", base),
            Triple(base, "https://disk.yandex.ru/d/x", "https://disk.yandex.ru/d/x"),
            Triple(starosta, "../../../ini/f.pdf", "https://lk.sut.ru/cabinet/ini/f.pdf"),
            Triple(starosta, "file.pdf", "https://lk.sut.ru/cabinet/project/cabinet/forms/file.pdf"),
            Triple(starosta, "/x/y.doc?a=b#c", "https://lk.sut.ru/x/y.doc?a=b#c"),
            Triple(starosta, "./a/./b/../c.txt", "https://lk.sut.ru/cabinet/project/cabinet/forms/a/c.txt"),
            Triple("https://lk.sut.ru", "x.pdf", "https://lk.sut.ru/x.pdf"),
        )
        for ((from, reference, expected) in cases) {
            assertEquals("$from + $reference", expected, LkUrls.join(from, reference))
        }
    }

    @Test
    fun `the cabinet's redirect to port 443 over http is repaired`() {
        assertEquals(
            "https://lk.sut.ru/cabinet/?login=yes",
            LkDirectHttp.fixMalformedRedirect("http://lk.sut.ru:443/cabinet/?login=yes".toHttpUrl()).toString(),
        )
        assertEquals(
            "https://lk.sut.ru/cabinet/",
            LkDirectHttp.fixMalformedRedirect("http://lk.sut.ru/cabinet/".toHttpUrl()).toString(),
        )
        assertEquals(
            "http://example.com:443/",
            LkDirectHttp.fixMalformedRedirect("http://example.com:443/".toHttpUrl()).toString(),
        )
    }

    @Test
    fun `the session cookie is read straight out of Set-Cookie`() {
        val headers = Headers.Builder()
            .add("Set-Cookie", "PHPSESSID=x; path=/")
            .add("Set-Cookie", "uid=1, miden=abc123; expires=Thu, 01 Jan 2027 00:00:00 GMT")
            .build()
        assertEquals("abc123", LkDirectHttp.midenIn(headers))
        assertNull(LkDirectHttp.midenIn(Headers.Builder().add("Set-Cookie", "miden=; path=/").build()))
    }

    @Test
    fun `a form value keeps only the unreserved characters`() {
        assertEquals("a-b.c_d~e", LkDirectHttp.formEncode("a-b.c_d~e"))
        assertEquals("%D0%BF%D0%B0%D1%80%D0%BE%D0%BB%D1%8C%20%2B%26%3D", LkDirectHttp.formEncode("пароль +&="))
    }

    @Test
    fun `the moment of receipt is stamped as the server stamps it`() {
        assertEquals("2026-11-20T15:00:00", LkPageParsers.timestamp(java.time.Instant.parse("2026-11-20T12:00:00.789Z")))
    }
}
