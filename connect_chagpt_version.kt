import kotlinx.coroutines.*
import org.jsoup.Jsoup
import org.jsoup.HttpStatusException
import org.slf4j.LoggerFactory
import java.net.UnknownHostException
import java.net.SocketTimeoutException
import kotlin.time.Duration.Companion.seconds

/**
 * Idiomatikusabb megoldás időzítésre és hálózati hívásra.
 * - Coroutine-alapú loop (nincs átfedés, egyszerű leállítás)
 * - Robustusabb hibakezelés és logging
 * - Biztonságosabb HTML-parsing (encoding autodetect, null-safe szelektor)
 */
fun main() {
    val logger = LoggerFactory.getLogger("Scrap_BestFmDebrecen")
    val bestfmUrl = "https://www.bestfmdebrecen.hu/netradio_now_fooldal.php"

    // Felügyelt scope IO dispatcherrel
    val job = SupervisorJob()
    val scope = CoroutineScope(Dispatchers.IO + job)

    // Graceful shutdown (Ctrl+C vagy leállítás esetén)
    Runtime.getRuntime().addShutdownHook(Thread {
        logger.info("Shutdown requested, cancelling jobs…")
        job.cancel()
        try {
            // Adjunk időt a korutinoknak a leállásra
            runBlocking { job.join() }
        } catch (_: CancellationException) {}
        logger.info("Shutdown complete.")
    })

    // Periodikus feladat: 40 másodpercenként
    scope.launch {
        while (isActive) {
            try {
                val fullString = fetchNowPlaying(bestfmUrl)
                if (fullString == null) {
                    logger.warn("Now-playing string not found")
                } else {
                    when (val pair = splitBy2PartsSong(fullString)) {
                        null -> logger.warn("No split pattern: {}", fullString)
                        else -> {
                            val (artist, title) = pair
                            if (artist == "NEWS" && title == "NEWS") {
                                // TODO insert "BESTFM" string to db
                                logger.info("BESTFM NEWS")
                            } else {
                                // TODO insert (artist, title) to db
                                logger.info("Good data to db {}", fullString)
                            }
                        }
                    }
                }
            } catch (e: UnknownHostException) {
                logger.warn("DNS/host not found: {}", bestfmUrl, e)
            } catch (e: SocketTimeoutException) {
                logger.warn("Socket timeout when fetching: {}", bestfmUrl, e)
            } catch (e: HttpStatusException) {
                logger.warn("HTTP {} for {}", e.statusCode, e.url, e)
            } catch (e: CancellationException) {
                // leállás esetén
                logger.info("Task cancelled")
                break
            } catch (e: Exception) {
                logger.error("Unexpected error", e)
            } finally {
                // Csak a futás UTÁN várunk 40 mp-et – nincs átfedés
                delay(40.seconds)
            }
        }
    }

    // Tartsuk életben a főszálat, amíg a scope él
    runBlocking { job.join() }
}

/**
 * Letöltés és parsing – a Jsoup autodetektálja az encodingot.
 * Visszaadja a teljes szöveget (pl. "ARTIST - TITLE"), vagy null-t, ha nem található.
 */
private fun fetchNowPlaying(url: String): String? {
    val doc = Jsoup
        .connect(url)
        .timeout(5000)
        .userAgent("Mozilla/5.0 (compatible; Bot/1.0; +https://example.com)")
        .referrer("https://www.google.com")
        .get() // Document, helyes encodinggal

    // Eredeti kód: doc.select("font")[1].text() – törékeny
    // Használjunk null-safe selectFirst-et.
    // TODO: ha lesz stabilabb CSS selector (id/class), cseréld arra.
    return doc.selectFirst("font:nth-of-type(2)")?.text()?.trim()
}

/**
 * Egyetlen sorból (pl. "ARTIST - TITLE") kinyeri az előadót és címet.
 * - Ha "telefonszam" szerepel benne, akkor ("NEWS","NEWS")
 * - Ha nincs legalább 1 " - " elválasztó, null
 * - Ha több elválasztó van, az UTOLSÓ " - " mentén vágunk (gyakori előadónevekben kötőjel)
 */
fun splitBy2PartsSong(raw: String): Pair<String, String>? {
    val s = raw.trim()
    if (s.contains("telefonszam", ignoreCase = true)) return "NEWS" to "NEWS"

    val sep = " - "
    val idx = s.lastIndexOf(sep)
    if (idx <= 0 || idx + sep.length >= s.length) return null

    val artist = s.substring(0, idx).trim()
    val title = s.substring(idx + sep.length).trim()
    if (artist.isEmpty() || title.isEmpty()) return null
    return artist to title
}

// =========================
// Design: általánosítható architektúra több rádióhoz
// Minták: Strategy + Composition. A fetch (letöltés) és parse (feldolgozás) külön felelősség.
// =========================

import java.time.Instant

data class NowPlaying(
    val artist: String,
    val title: String,
    val raw: String,
    val sourceId: String,
    val fetchedAt: Instant = Instant.now(),
    val isNews: Boolean = false
)

/**
 * Legfelső szint: bármely rádióhoz implementálható.
 * getNowPlaying() belül használhat fetchert + parsert (kompozíció), vagy sajátot.
 */
interface NowPlayingProvider {
    val id: String
    suspend fun getNowPlaying(): NowPlaying?
}

/** Letöltési stratégia (HTTP/HTML/JSON stb.) */
fun interface TextFetcher { suspend fun fetch(): String }

/** Parser stratégia: szöveg -> NowPlaying */
fun interface NowPlayingParser { fun parse(text: String): NowPlaying? }

/**
 * Általános, újrahasznosítható implementáció: külön Fetcher + Parser injektálva.
 */
class GenericNowPlayingProvider(
    override val id: String,
    private val fetcher: TextFetcher,
    private val parser: NowPlayingParser
) : NowPlayingProvider {
    override suspend fun getNowPlaying(): NowPlaying? = parser.parse(fetcher.fetch())
}

// -------------------------
// Példa 1: HTML oldalról jövő szöveg (Jsoup autodetect + CSS szelektor)
// -------------------------
class JsoupTextFetcher(
    private val url: String,
    private val cssSelector: String
) : TextFetcher {
    override suspend fun fetch(): String {
        val doc = Jsoup
            .connect(url)
            .timeout(5000)
            .userAgent("Mozilla/5.0 (compatible; Bot/1.0)")
            .referrer("https://www.google.com")
            .get()
        return doc.selectFirst(cssSelector)?.text()?.trim()
            ?: error("Selector not found: $cssSelector")
    }
}

class DashSeparatedParser(
    private val newsKeyword: Regex = Regex("telefonszam", RegexOption.IGNORE_CASE),
    private val sep: String = " - "
) : NowPlayingParser {
    override fun parse(text: String): NowPlaying? {
        val s = text.trim()
        if (newsKeyword.containsMatchIn(s)) return NowPlaying("NEWS", "NEWS", s, sourceId = "unknown", isNews = true)
        val idx = s.lastIndexOf(sep)
        if (idx <= 0 || idx + sep.length >= s.length) return null
        val artist = s.substring(0, idx).trim()
        val title = s.substring(idx + sep.length).trim()
        if (artist.isEmpty() || title.isEmpty()) return null
        return NowPlaying(artist, title, s, sourceId = "unknown")
    }
}

// -------------------------
// Példa 2: JSON API-t adó rádió (fetcher JSON stringet ad vissza, a parser kiolvassa)
// -------------------------
class SimpleJsonFetcher(private val url: String) : TextFetcher {
    override suspend fun fetch(): String {
        // Jsoup-pal egyszerű GET textre
        return Jsoup.connect(url).ignoreContentType(true).get().body().text()
    }
}

class JsonNowPlayingParser(
    private val artistKey: String = "artist",
    private val titleKey: String = "title"
) : NowPlayingParser {
    override fun parse(text: String): NowPlaying? {
        // Minimal kulcs-érték kinyerés idézőjelek között (regex nélkül, hogy egyszerű maradjon itt)
        fun extract(key: String): String? {
            val needle = '"' + key + '"' + ':' + '"'
            val idx = text.indexOf(needle)
            if (idx < 0) return null
            val start = idx + needle.length
            val end = text.indexOf('"', start)
            if (end < 0) return null
            return text.substring(start, end)
        }
        val artist = extract(artistKey)
        val title = extract(titleKey)
        val raw = text.take(512)
        return if (artist != null && title != null) NowPlaying(artist, title, raw, sourceId = "unknown") else null
    }
}

// -------------------------
// Registry/Factory: több rádió támogatása egyszerre
// -------------------------
object ProviderFactory {
    fun bestFmDebrecen(): NowPlayingProvider = GenericNowPlayingProvider(
        id = "bestfm-debrecen",
        fetcher = JsoupTextFetcher(
            url = "https://www.bestfmdebrecen.hu/netradio_now_fooldal.php",
            cssSelector = "font:nth-of-type(2)" // TODO: ha lesz stabilabb selector, cseréld
        ),
        parser = DashSeparatedParser()
    )

    fun jsonBased(id: String, url: String, artistKey: String, titleKey: String): NowPlayingProvider =
        GenericNowPlayingProvider(
            id = id,
            fetcher = SimpleJsonFetcher(url),
            parser = JsonNowPlayingParser(artistKey, titleKey)
        )
}

// -------------------------
// Használat: több provider párhuzamosan, ugyanazzal az időzítéssel
// -------------------------
fun runAllProviders(scope: CoroutineScope, providers: List<NowPlayingProvider>) {
    val logger = LoggerFactory.getLogger("NowPlayingScheduler")
    providers.forEach { provider ->
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val np = provider.getNowPlaying()
                    if (np == null) {
                        logger.warn("{}: no data", provider.id)
                    } else if (np.isNews) {
                        logger.info("{}: NEWS", provider.id)
                        // TODO: persist news
                    } else {
                        logger.info("{}: {} - {}", provider.id, np.artist, np.title)
                        // TODO: persist song
                    }
                } catch (e: Exception) {
                    logger.warn("{}: error fetching/parsing", provider.id, e)
                } finally {
                    delay(40.seconds)
                }
            }
        }
    }
}

// Példa main-ben való használatra:
// val providers = listOf(
//     ProviderFactory.bestFmDebrecen(),
//     ProviderFactory.jsonBased(
//         id = "cool-radio-json",
//         url = "https://api.example.com/nowplaying",
//         artistKey = "artistName",
//         titleKey = "trackTitle"
//     )
// )
// runAllProviders(scope, providers)
