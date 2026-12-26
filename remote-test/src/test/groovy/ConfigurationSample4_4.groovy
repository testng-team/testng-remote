import org.testng.annotations.Configuration
import org.testng.annotations.Test

/** The same as ConfigurationSample, with the only configuration annotation of TestNG 4.4.7. */
class ConfigurationSample4_4 {

    @Configuration(beforeTestClass = true)
    void failingConfiguration() {
        throw new IllegalStateException("Expected failure")
    }

    @Configuration(beforeTestMethod = true)
    void skippedConfiguration() {
    }

    @Test
    void skippedTest() {
    }

    @Test
    void excludedWithDescription() {
    }
}
