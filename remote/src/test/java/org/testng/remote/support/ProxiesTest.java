package org.testng.remote.support;

import java.lang.reflect.InvocationHandler;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Callable;

import org.testng.Assert;
import org.testng.annotations.Test;

public class ProxiesTest {

  private static final InvocationHandler HANDLER = (proxy, method, args) -> method.getName();

  @Test
  public void passesTheMethodsOfTheInterfaceToTheHandler() throws Exception {
    Assert.assertEquals(Proxies.implement(Callable.class, HANDLER).call(), "call");
  }

  @Test
  public void aProxyIsEqualOnlyToItself() {
    Object proxy = Proxies.implement(Callable.class, HANDLER);
    Object other = Proxies.implement(Callable.class, HANDLER);

    Assert.assertTrue(proxy.equals(proxy));
    Assert.assertFalse(proxy.equals(other));
    Assert.assertFalse(proxy.equals(HANDLER));
    Assert.assertFalse(proxy.equals(null));
    Assert.assertEquals(proxy.hashCode(), proxy.hashCode());

    Set<Object> set = new HashSet<>(Arrays.asList(proxy, other, proxy));
    Assert.assertEquals(set.size(), 2);
    Assert.assertTrue(set.remove(proxy));
    Assert.assertFalse(set.contains(proxy));
  }

  @Test
  public void toStringNamesTheInterface() {
    String text = Proxies.implement(Callable.class, HANDLER).toString();
    Assert.assertTrue(text.contains("Callable"), text);
  }
}
