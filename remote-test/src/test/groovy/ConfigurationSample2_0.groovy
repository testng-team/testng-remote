import com.beust.testng.annotations.Configuration
import com.beust.testng.annotations.Test

/** Uses only what TestNG 2.0 has. This version runs a test even if a configuration method failed before it. */
class ConfigurationSample2_0 {

    @Configuration(beforeTestClass = true)
    void failingConfiguration() {
        throw new IllegalStateException("Expected failure")
    }

    @Test
    void runsAnyway() {
    }
}
