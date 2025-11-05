import org.junit.jupiter.api.DisplayName
import kotlin.test.Test
import kotlin.test.assertEquals

class ReverseTest {

    @Test
    @DisplayName("reverseText() – alap eset")
    fun `visszafele olvasás helyesen működik`() {
        val result = reverseText("Hello")
        assertEquals("olleH", result)
    }
}

fun reverseText(input: String): String {
    return input.reversed()
}