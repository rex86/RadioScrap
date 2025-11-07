import org.jsoup.Jsoup
import org.slf4j.LoggerFactory
import java.io.IOException
import java.net.ConnectException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

fun main(): Unit {

    val bestfmUrl = "https://www.bestfmdebrecen.hu/netradio_now_fooldal.php"
    val logger = LoggerFactory.getLogger("Scrap_BestFmDebrecen")

    val scheduler = Executors.newSingleThreadScheduledExecutor()

    scheduler.scheduleAtFixedRate({

        try {
            // Connect
            val response = Jsoup.connect(bestfmUrl).timeout(5000).execute()
            val body = response.bodyAsBytes()
            val html = String(body, Charsets.ISO_8859_1)
            val doc = Jsoup.parse(html)

            // Get data
            val fullString = doc.select("font")[1].text()

            // Split data to artist and title
            val splitted = splitBy2PartsSong(fullString)

            if (splitted == null) {
                logger.warn("No split pattern: $fullString")
            } else if ("NEWS" in splitted.first) {
                //TODO insert "BESTFM" string to db
                logger.info("BESTFM NEWS")
            } else {
                //TODO insert string to db
                logger.info("Good data to db $fullString")
            }
        } catch (e: ConnectException) {
            logger.warn("Hálózati hiba, az oldal nem érhető el: ${bestfmUrl}")
        } catch (e: org.jsoup.HttpStatusException) {
            logger.warn("HTTP Hiba kód:${e.statusCode} - az oldal nem töltődik be: ${e.url}")
        } catch (e: Exception) {
            println("Ismeretlen hiba")
            logger.error("Ismeretlen hiba ${e.message}")
        }

    }, 0, 40, TimeUnit.SECONDS)


}

fun splitBy2PartsSong(fullString: String): Pair<String, String>? {
    val pattern = " - "
    var artist = ""
    var title = ""
    val numOfPart = fullString
        .trim()
        .split(pattern).size


    if (fullString.contains("telefonszam")) {
        artist = "NEWS"
        title = "NEWS"
        return artist to title
    }
    if (numOfPart < 2) {
        return null
    }

    if (numOfPart == 2) {
        val parts = fullString.split(pattern)
        artist = parts[0]
        title = parts[1]
    } else if (numOfPart > 2) {
        val lastIndexOfPattern = fullString.lastIndexOf(pattern)
        artist = fullString.substring(0, lastIndexOfPattern).trim()
        title = fullString.substring(lastIndexOfPattern + pattern.length).trim()

    }
    return artist to title

}

fun ezCsinalValamit(name:String): String{
    TODO("Implement later")
}