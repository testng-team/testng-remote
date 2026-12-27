package sample;

import java.util.ArrayList;
import java.util.List;
import org.testng.IMethodInstance;
import org.testng.IMethodInterceptor;
import org.testng.ITestContext;

/** An interceptor of the user. */
public class KeepOneMethod implements IMethodInterceptor {

  @Override
  public List<IMethodInstance> intercept(List<IMethodInstance> methods, ITestContext context) {
    List<IMethodInstance> result = new ArrayList<>();
    for (IMethodInstance method : methods) {
      if (method.getMethod().getMethodName().equals("passes")) {
        result.add(method);
      }
    }
    return result;
  }
}
