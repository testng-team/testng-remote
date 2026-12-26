package org.testng.remote;

import com.beust.jcommander.ParameterException;
import org.testng.Assert;
import org.testng.CommandLineArgs;
import org.testng.TestNGException;
import org.testng.annotations.Test;
import org.testng.remote.support.RemoteTestNG7_9;
import org.testng.xml.XmlSuite;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.TreeSet;

/** Checks {@link TestNGArgs} with the TestNG versions that this module uses in its tests. */
public class TestNGArgs7_9Test {

  @Test
  public void everyOptionOfTestNGIsKnown() {
    Set<String> known = new TreeSet<>();
    for (Field field : TestNGArgs.class.getDeclaredFields()) {
      known.add(field.getName());
    }

    Set<String> missing = new TreeSet<>();
    for (Field field : CommandLineArgs.class.getFields()) {
      if (!Modifier.isStatic(field.getModifiers()) && !known.contains(field.getName())) {
        missing.add(field.getName());
      }
    }

    Assert.assertTrue(missing.isEmpty(), "missing in TestNGArgs: " + missing);
  }

  @Test
  public void anEmptyCommandLineKeepsEveryDefault() throws Exception {
    CommandLineArgs expected = new CommandLineArgs();

    CommandLineArgs actual = parse();

    for (Field field : CommandLineArgs.class.getFields()) {
      if (!Modifier.isStatic(field.getModifiers())) {
        Assert.assertEquals(field.get(actual), field.get(expected), field.getName());
      }
    }
  }

  @Test
  public void convertsTheParallelMode() {
    Assert.assertEquals(parse("-parallel", "tests").parallelMode, XmlSuite.ParallelMode.TESTS);
    Assert.assertEquals(parse("-parallel", "METHODS").parallelMode, XmlSuite.ParallelMode.METHODS);
  }

  @Test(expectedExceptions = TestNGException.class,
      expectedExceptionsMessageRegExp = "(?s).*Invalid value for the option -parallel: unknown.*")
  public void refusesAnUnknownParallelMode() {
    parse("-parallel", "unknown");
  }

  @Test
  public void aFlagTurnsItsSettingOn() {
    CommandLineArgs args = parse("-includeAllDataDrivenTestsWhenSkipping", "-ignoreMissedTestNames");

    Assert.assertTrue(args.includeAllDataDrivenTestsWhenSkipping);
    Assert.assertTrue(args.ignoreMissedTestNames);
  }

  // This setting is on by default, so its flag turns it off. The parser of TestNG does the same.
  @Test
  public void alwaysRunListenersIsAFlagThatTurnsTheSettingOff() {
    Assert.assertFalse(parse("-alwaysrunlisteners").alwaysRunListeners);
  }

  @Test(expectedExceptions = ParameterException.class,
      expectedExceptionsMessageRegExp = "(?s).*at least one testng.xml.*")
  public void refusesACommandLineThatSelectsNothing() {
    new RemoteTestNG7_9().configure(TestNGArgs.parse("-verbose", "1"));
  }

  private static CommandLineArgs parse(String... args) {
    return CommandLineArgsFactory.create(TestNGArgs.parse(new RemoteArgs(), args));
  }
}
