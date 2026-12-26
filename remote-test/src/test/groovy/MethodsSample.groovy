import org.testng.annotations.DataProvider
import org.testng.annotations.Test

/** Uses only what TestNG 4.4.7 has. */
class MethodsSample {

    @DataProvider(name = "values")
    Object[][] values() {
        return [["a", 1], ["b", 2]] as Object[][]
    }

    @Test(dataProvider = "values")
    void withParameters(String text, int number) {
    }

    @Test(invocationCount = 3)
    void repeated() {
    }

    @Test
    void excluded() {
    }
}
