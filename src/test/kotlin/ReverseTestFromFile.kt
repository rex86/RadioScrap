import org.junit.jupiter.api.Test;
import java.io.File
import kotlin.test.assertEquals

class ReverseTestFromFile {

    @Test
    fun `tesztesetek fájlból`() {
        val file = File("src/test/resources/test_cases.txt")

        file.forEachLine { line ->
                val parts = line.split(" - ")
            if (parts.size == 2) {
                val input = parts[0].trim()
                val expected = parts[1].trim()

                val actual = reverseText(input)
                assertEquals(expected, actual, "Hiba: $input -> $actual (várt: $expected)")
            }
        }
    }
}