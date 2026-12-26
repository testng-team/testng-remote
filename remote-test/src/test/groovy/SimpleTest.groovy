import org.testng.annotations.Test

class SimpleTest {

    @Test
    void testPass() {
        println "testPass"
    }

    @Test
    void testFail() {
        throw new AssertionError("Expected failure")
    }

    @Test(dependsOnMethods = "testFail")
    void testSkip() {
        println "testSkip"
    }
}
