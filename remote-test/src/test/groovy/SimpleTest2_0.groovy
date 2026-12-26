import com.beust.testng.annotations.Test

/** The same as SimpleTest, for TestNG 2.0 and 2.1. They have another package, and 2.0 has no dependsOnMethods. */
class SimpleTest2_0 {

    @Test
    void testPass() {
    }

    @Test(groups = "failing")
    void testFail() {
        throw new AssertionError("Expected failure")
    }

    @Test(dependsOnGroups = "failing")
    void testSkip() {
    }
}
