package org.testng.remote.support;

import org.testng.TestNG;
import org.testng.cli.CliConfigurer;
import org.testng.cli.CliOptions;
import org.testng.remote.TestNGArgs;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Objects;
import java.util.TreeSet;

/**
 * Configures TestNG with the code of its own command line.
 *
 * <p>TestNG 7.13 has it in its jar. From 8.0, it is in <code>testng-cli</code>, which only the tests
 * of this module use.
 */
final class ConfiguredByCli {

  private ConfiguredByCli() {}

  static TestNG with(String... args) throws ReflectiveOperationException {
    TestNGArgs source = TestNGArgs.parse(args);
    CliOptions options = new CliOptions();
    for (String name : fieldsSetBy(args)) {
      Field field = CliOptions.class.getField(name);
      Object value = TestNGArgs.class.getField(name).get(source);
      field.set(options, field.getType().isEnum()
          ? TestNGArgs.toEnum(field.getType(), name, value.toString()) : value);
    }
    TestNG result = new TestNG();
    CliConfigurer.configure(result, options);
    return result;
  }

  /** Returns the names of the fields that these arguments change. */
  static Collection<String> fieldsSetBy(String... args) throws IllegalAccessException {
    TestNGArgs defaults = TestNGArgs.parse();
    TestNGArgs actual = TestNGArgs.parse(args);
    Collection<String> result = new TreeSet<>();
    for (Field field : TestNGArgs.class.getFields()) {
      if (!Objects.equals(field.get(actual), field.get(defaults))) {
        result.add(field.getName());
      }
    }
    return result;
  }

  /** Returns the options of TestNG that are not in the given fields. */
  static Collection<String> optionsMissingIn(Collection<String> fields) {
    Collection<String> result = new TreeSet<>();
    for (Field field : CliOptions.class.getFields()) {
      if (!Modifier.isStatic(field.getModifiers()) && !fields.contains(field.getName())) {
        result.add(field.getName());
      }
    }
    return result;
  }
}
