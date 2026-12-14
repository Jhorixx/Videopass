package com.example

import com.example.shield.AdBlockEngine
import com.example.shield.StreamFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockEngineTest {

    @Test
    fun `extractRootDomain normalizes subdomains and ccTLDs`() {
        assertEquals("site.com", AdBlockEngine.extractRootDomain("sub.site.com"))
        assertEquals("example.co.uk", AdBlockEngine.extractRootDomain("video.cdn.example.co.uk"))
        assertEquals("stream.org", AdBlockEngine.extractRootDomain("stream.org"))
    }

    @Test
    fun `normalizeUserUrl prepends https and rejects invalid hosts`() {
        assertEquals("https://example.com/watch", AdBlockEngine.normalizeUserUrl("example.com/watch"))
        assertEquals("http://test.org", AdBlockEngine.normalizeUserUrl("  http://test.org  "))
        assertNull(AdBlockEngine.normalizeUserUrl("   "))
        assertNull(AdBlockEngine.normalizeUserUrl("not a url"))
    }

    @Test
    fun `ad url and scheme filtering works accurately`() {
        assertTrue(AdBlockEngine.isAdUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(AdBlockEngine.isAdUrl("https://cdn.popads.net/pop.js"))
        assertFalse(AdBlockEngine.isAdUrl("https://cdn.example.com/video/movie.mp4"))

        assertTrue(AdBlockEngine.isHttpOrHttps("https://example.com"))
        assertFalse(AdBlockEngine.isHttpOrHttps("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(AdBlockEngine.isHttpOrHttps("market://details?id=com.spam"))
    }

    @Test
    fun `domain locking permits subdomains and blocks external domains`() {
        assertTrue(AdBlockEngine.isSameRootDomain("https://cdn2.site.com/player", "site.com"))
        assertFalse(AdBlockEngine.isSameRootDomain("https://malicious-redirect.xyz/ad", "site.com"))
    }

    @Test
    fun `detectStreamFormat identifies all video containers and playlists`() {
        assertEquals(StreamFormat.MP4, AdBlockEngine.detectStreamFormat("https://cdn.site.com/clip.mp4?token=123"))
        assertEquals(StreamFormat.WEBM, AdBlockEngine.detectStreamFormat("https://cdn.site.com/clip.webm"))
        assertEquals(StreamFormat.MKV, AdBlockEngine.detectStreamFormat("https://cdn.site.com/movie.mkv"))
        assertEquals(StreamFormat.MOV, AdBlockEngine.detectStreamFormat("https://cdn.site.com/reel.mov"))
        assertEquals(StreamFormat.AVI, AdBlockEngine.detectStreamFormat("https://cdn.site.com/archive.avi"))
        assertEquals(StreamFormat.M4V, AdBlockEngine.detectStreamFormat("https://cdn.site.com/clip.m4v"))
        assertEquals(StreamFormat.THREE_GP, AdBlockEngine.detectStreamFormat("https://cdn.site.com/mobile.3gp"))
        assertEquals(StreamFormat.FLV, AdBlockEngine.detectStreamFormat("https://cdn.site.com/legacy.flv"))
        assertEquals(StreamFormat.OGV, AdBlockEngine.detectStreamFormat("https://cdn.site.com/open.ogv"))
        assertEquals(StreamFormat.M3U8, AdBlockEngine.detectStreamFormat("https://edge.site.com/hls/master.m3u8?exp=99"))
        assertEquals(StreamFormat.MPD, AdBlockEngine.detectStreamFormat("https://edge.site.com/dash/stream.mpd"))
        assertEquals(StreamFormat.WEBM, AdBlockEngine.detectStreamFormat("https://cdn.site.com/playback?id=42", "video/webm"))
        assertEquals(StreamFormat.MP4, AdBlockEngine.detectStreamFormat("https://cdn.site.com/stream?mime=video/mp4"))
        assertNull(AdBlockEngine.detectStreamFormat("https://site.com/poster.jpg"))
        assertNull(AdBlockEngine.detectStreamFormat("blob:https://site.com/1234-5678"))
    }
}
