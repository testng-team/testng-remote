package org.testng.remote;

import com.beust.jcommander.ParameterDescription;

import org.testng.CommandLineArgs;
import org.testng.TestNGException;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

/** Creates the {@link CommandLineArgs} that configure the TestNG versions before 7.13. */
final class CommandLineArgsFactory {

  // RemoteTestNG reads these options itself.
  private static final List<String> CONNECTION_OPTIONS = Arrays.asList("debug", "host", "port");

  private CommandLineArgsFactory() {}

  /**
   * Copies the options that the command line gives. The others keep the default value of the TestNG
   * version in use.
   *
   * @throws TestNGException if this TestNG version does not have one of the options
   */
  static CommandLineArgs create(TestNGArgs args) {
    CommandLineArgs result = new CommandLineArgs();
    result.suiteFiles = args.suiteFiles;
    for (ParameterDescription option : args.givenOptions()) {
      if (!CONNECTION_OPTIONS.contains(option.getParameterized().getName())) {
        copy(option, result);
      }
    }
    return result;
  }

  private static void copy(ParameterDescription option, CommandLineArgs target) {
    String name = option.getLongestName();
    Object value = option.getParameterized().get(option.getObject());
    try {
      Field field = CommandLineArgs.class.getField(option.getParameterized().getName());
      Class<?> type = field.getType();
      field.set(target, type.isEnum() ? TestNGArgs.toEnum(type, name, value.toString()) : value);
    } catch (NoSuchFieldException e) {
      throw TestNGArgs.unsupported(name);
    } catch (IllegalAccessException e) {
      throw new TestNGException("Cannot set the option " + name, e);
    }
  }
}
