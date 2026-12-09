package com.axonivy.utils.rule.engine.engine.internal;

import com.axonivy.utils.rule.engine.RuleEngineConfig;
import com.axonivy.utils.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.rule.engine.jit.JitDmnEngine;

import ch.ivyteam.ivy.environment.Ivy;

/** The client of the DMN engine: the JIT executor of Apache KIE inside the Ivy Engine. */
public final class Engines {

  private interface Logs {
    String ENGINE = "Rule engine: the rules are evaluated by the JIT executor of Apache KIE inside the Ivy Engine, "
        + "they can be edited at runtime.";
  }

  private static volatile boolean logged;

  private Engines() {}

  public static RuleEngineClient client(RuleEngineConfig config) {
    var client = RuleEngineClient.builder().engine(JitDmnEngine.instance()).timeout(config.timeout()).build();
    log();
    return client;
  }

  public static void forget() {
    logged = false;
  }

  private static void log() {
    if (logged) {
      return;
    }
    logged = true;
    try {
      Ivy.log().info(Logs.ENGINE);
    } catch (RuntimeException ex) {
      // no Ivy log outside of a request
    }
  }
}
