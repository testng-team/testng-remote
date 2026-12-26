import org.testng.annotations.BeforeClass
import org.testng.annotations.BeforeMethod
import org.testng.annotations.Test

/** Its annotations exist since TestNG 5.0. */
class ConfigurationSample {

    @BeforeClass
    void failingConfiguration() {
        throw new IllegalStateException("Expected failure")
    }

    @BeforeMethod
    void skippedConfiguration() {
    }

    @Test
    void skippedTest() {
    }

    @Test(description = "why it is excluded")
    void excludedWithDescription() {
    }
}
