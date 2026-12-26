package org.testng.remote;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Objects;
import java.util.TreeSet;

/** Gives the tests of the other packages access to the parser. */
public final class TestNGArgsParser {

  private TestNGArgsParser() {}

  public static TestNGArgs parse(String... args) {
    return TestNGArgs.parse(new RemoteArgs(), args);
  }

  /** Returns the names of the fields that these arguments change. */
  public static Collection<String> fieldsSetBy(String... args) throws IllegalAccessException {
    TestNGArgs defaults = parse();
    TestNGArgs actual = parse(args);
    Collection<String> result = new TreeSet<>();
    for (Field field : TestNGArgs.class.getFields()) {
      if (!Modifier.isStatic(field.getModifiers())
          && !Objects.equals(field.get(actual), field.get(defaults))) {
        result.add(field.getName());
      }
    }
    return result;
  }
}
