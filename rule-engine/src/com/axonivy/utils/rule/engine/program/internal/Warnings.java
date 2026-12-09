package com.axonivy.utils.rule.engine.program.internal;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import ch.ivyteam.ivy.environment.Ivy;

/** Warnings of the Business Rule Task, each logged once: its element would repeat them on every run. */
final class Warnings {

  private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

  private Warnings() {}

  static void once(String warning) {
    if (LOGGED.add(warning)) {
      Ivy.log().warn(warning);
    }
  }
}
