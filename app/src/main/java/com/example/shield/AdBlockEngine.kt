package com.example.shield

import android.net.Uri
import java.util.Locale

object AdBlockEngine {

    private val adDomainPatterns: List<Regex> = listOf(
        Regex(".*doubleclick\\.net.*", RegexOption.IGNORE_CASE),
        Regex(".*googlesyndication\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*googleadservices\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*adservice\\.google\\..*", RegexOption.IGNORE_CASE),
        Regex(".*adnxs\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*popads\\.net.*", RegexOption.IGNORE_CASE),
        Regex(".*popcash\\.net.*", RegexOption.IGNORE_CASE),
        Regex(".*propellerads\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*exoclick\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*juicyads\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*trafficjunky\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*clickadu\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*hilltopads\\.net.*", RegexOption.IGNORE_CASE),
        Regex(".*adsterra\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*highperformanceformat\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*acscdn\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*tsyndicate\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*onclkds\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*outbrain\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*taboola\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*mgid\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*revcontent\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*adskeeper\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*adsrvr\\.org.*", RegexOption.IGNORE_CASE),
        Regex(".*pubmatic\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*rubiconproject\\.com.*", RegexOption.IGNORE_CASE),
        Regex(".*openx\\.net.*", RegexOption.IGNORE_CASE),
        Regex(".*criteo\\.com.*", RegexOption.IGNORE_CASE),
    )

    private val twoLabelTlds = setOf(
        "co.uk", "org.uk", "ac.uk", "com.au", "net.au", "co.jp", "co.kr", "com.br", "co.in",
    )

    private val mediaUrlRegex = Regex(
        """\.(mp4|m3u8|mpd|webm)(\?.*|#.*|$)""",
        RegexOption.IGNORE_CASE,
    )

    fun normalizeUserUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
        val host = uri.host?.trim().orEmpty()
        if (host.isEmpty() || (!host.contains('.') && host != "localhost")) return null
        return withScheme
    }

    fun extractRootDomain(host: String): String {
        val cleanHost = host.lowercase(Locale.US).trim().removeSuffix(".")
        val parts = cleanHost.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return cleanHost
        val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        return if (parts.size >= 3 && lastTwo in twoLabelTlds) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    fun isHttpOrHttps(url: String): Boolean {
        val lower = url.lowercase(Locale.US).trim()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    fun isSameRootDomain(url: String, lockedRootDomain: String): Boolean {
        val host = runCatching { Uri.parse(url).host }.getOrNull() ?: return false
        return extractRootDomain(host) == lockedRootDomain.lowercase(Locale.US)
    }

    fun isAdUrl(url: String): Boolean {
        return adDomainPatterns.any { it.matches(url) }
    }

    fun detectStreamFormat(url: String): StreamFormat? {
        val match = mediaUrlRegex.find(url) ?: return null
        return when (match.groupValues[1].lowercase(Locale.US)) {
            "mp4" -> StreamFormat.MP4
            "webm" -> StreamFormat.WEBM
            "m3u8" -> StreamFormat.M3U8
            "mpd" -> StreamFormat.MPD
            else -> null
        }
    }

    fun buildShieldAndScannerScript(
        adBlockCssEnabled: Boolean,
        antiAdblockEnabled: Boolean,
        popupBlockerEnabled: Boolean,
    ): String {
        val popupOverride = if (popupBlockerEnabled) {
            "window.open = function() { return null; };"
        } else {
            ""
        }

        val antiAdblockScript = if (antiAdblockEnabled) {
            """
            const fakeProps = {
              canRunAds: true,
              isAdBlockActive: false,
              adblockEnabled: false,
              adsLoaded: true,
              google_ad_status: 1
            };
            for (const [key, val] of Object.entries(fakeProps)) {
              try {
                Object.defineProperty(window, key, {
                  get: () => val,
                  set: () => {},
                  configurable: false
                });
              } catch (e) {}
            }
            """.trimIndent()
        } else {
            ""
        }

        val cssBlockScript = if (adBlockCssEnabled) {
            """
            function injectHideCss() {
              if (document.getElementById('streamshield-hide-css')) return;
              const style = document.createElement('style');
              style.id = 'streamshield-hide-css';
              style.textContent = ".adsbygoogle, [id*='ad-banner'], [class*='ad-banner'], [class*='popup-overlay'], [id*='adblock'], [class*='adblock'], [class*='ad-overlay'], [id*='popunder'] { display: none !important; visibility: hidden !important; pointer-events: none !important; }";
              (document.head || document.documentElement).appendChild(style);
            }
            """.trimIndent()
        } else {
            "function injectHideCss() {}"
        }

        val overlayCleaner = if (adBlockCssEnabled || antiAdblockEnabled) {
            """
            function cleanOverlays() {
              injectHideCss();
              if (document.body && document.body.style.overflow === 'hidden') {
                document.body.style.overflow = 'auto';
              }
              if (document.documentElement && document.documentElement.style.overflow === 'hidden') {
                document.documentElement.style.overflow = 'auto';
              }
              const candidates = document.querySelectorAll('div, a, ins');
              for (const el of candidates) {
                const style = window.getComputedStyle(el);
                const zIndex = parseInt(style.zIndex, 10);
                const isOverlay = (style.position === 'fixed' || style.position === 'absolute') && zIndex > 999;
                const isTransparent = parseFloat(style.opacity) === 0 || style.backgroundColor === 'rgba(0, 0, 0, 0)';
                if (isOverlay && isTransparent && !el.querySelector('video') && !el.querySelector('iframe')) {
                  el.remove();
                }
              }
            }
            """.trimIndent()
        } else {
            "function cleanOverlays() {}"
        }

        return """
        (function() {
          $popupOverride
          $antiAdblockScript
          $cssBlockScript
          $overlayCleaner

          const reported = window.__streamShieldReported || (window.__streamShieldReported = new Set());
          function reportMedia(url, sourceTag) {
            if (!url || reported.has(url)) return;
            if (!/\.(mp4|m3u8|mpd|webm)(\?|#|$)/i.test(url)) return;
            reported.add(url);
            if (window.StreamShieldBridge && window.StreamShieldBridge.onMediaCaptured) {
              window.StreamShieldBridge.onMediaCaptured(url, sourceTag);
            }
          }

          function scanMedia() {
            document.querySelectorAll('video, source').forEach(el => {
              if (el.src) reportMedia(el.src, 'DOM <' + el.tagName.toLowerCase() + '>');
              if (el.currentSrc) reportMedia(el.currentSrc, 'DOM player');
            });
            if (window.performance && performance.getEntriesByType) {
              performance.getEntriesByType('resource').forEach(entry => {
                if (entry.name) reportMedia(entry.name, 'Performance API');
              });
            }
          }

          cleanOverlays();
          scanMedia();
          if (!window.__streamShieldIntervalInstalled) {
            window.__streamShieldIntervalInstalled = true;
            document.addEventListener('DOMContentLoaded', () => {
              cleanOverlays();
              scanMedia();
            });
            setInterval(() => {
              cleanOverlays();
              scanMedia();
            }, 1500);
          }
        })();
        """.trimIndent()
    }
}
