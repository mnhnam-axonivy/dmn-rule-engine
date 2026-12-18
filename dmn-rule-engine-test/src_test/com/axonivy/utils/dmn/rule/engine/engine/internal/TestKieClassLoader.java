package com.axonivy.utils.dmn.rule.engine.engine.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TestKieClassLoader {

  private final ClassLoader caller = new ClassLoader(null) {};
  private ClassLoader original;

  @BeforeEach
  void callerWithItsOwnClassLoader() {
    original = Thread.currentThread().getContextClassLoader();
    Thread.currentThread().setContextClassLoader(caller);
  }

  @AfterEach
  void restore() {
    Thread.currentThread().setContextClassLoader(original);
  }

  @Test
  void run_usesTheClassLoaderOfTheConnector() {
    var used = KieClassLoader.run(() -> Thread.currentThread().getContextClassLoader());

    assertThat(used).isSameAs(KieClassLoader.class.getClassLoader());
    assertThat(Thread.currentThread().getContextClassLoader()).isSameAs(caller);
  }

  @Test
  void run_restoresTheClassLoaderOfTheCallerAfterAFailure() {
    assertThatThrownBy(() -> KieClassLoader.run(() -> {
      throw new IllegalStateException("KIE failed");
    })).hasMessage("KIE failed");

    assertThat(Thread.currentThread().getContextClassLoader()).isSameAs(caller);
  }
}
