import com.beust.testng.annotations.Configuration
import com.beust.testng.annotations.Test

/** Uses only what TestNG 2.0 has. */
class MethodsSample2_0 {

    @Configuration(beforeTestClass = true)
    void configuration() {
    }

    @Test
    void passing() {
    }

    @Test
    void failing() {
        throw new IllegalStateException("Expected failure")
    }
}
