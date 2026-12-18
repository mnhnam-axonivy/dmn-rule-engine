package com.axonivy.utils.dmn.rule.engine.engine.internal;

import java.util.function.Supplier;

/** KIE loads its services through the context class loader, so every call to KIE must run inside {@link #run}. */
public final class KieClassLoader {

  private KieClassLoader() {}

  public static <T> T run(Supplier<T> call) {
    var thread = Thread.currentThread();
    var previous = thread.getContextClassLoader();
    thread.setContextClassLoader(KieClassLoader.class.getClassLoader());
    try {
      return call.get();
    } finally {
      thread.setContextClassLoader(previous);
    }
  }
}
