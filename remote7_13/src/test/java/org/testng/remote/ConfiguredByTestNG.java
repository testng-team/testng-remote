package org.testng.remote;

import org.testng.CommandLineArgs;
import org.testng.TestNG;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.TreeSet;

/** Configures TestNG with its own method, which TestNG 9.0 removes. */
public final class ConfiguredByTestNG extends TestNG {

  private ConfiguredByTestNG(CommandLineArgs args) {
    configure(args);
  }

  public static TestNG with(String... args) {
    return new ConfiguredByTestNG(CommandLineArgsFactory.create(TestNGArgsParser.parse(args)));
  }

  /** Returns the options of TestNG that are not in the given fields. */
  public static Collection<String> optionsMissingIn(Collection<String> fields) {
    Collection<String> result = new TreeSet<>();
    for (Field field : CommandLineArgs.class.getFields()) {
      if (!Modifier.isStatic(field.getModifiers()) && !fields.contains(field.getName())) {
        result.add(field.getName());
      }
    }
    return result;
  }
}
