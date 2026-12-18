package com.axonivy.utils.dmn.rule.engine.engine.internal;

import com.axonivy.utils.dmn.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.dmn.rule.engine.jit.JitDmnEngine;

import ch.ivyteam.ivy.environment.Ivy;

public final class Engines {

  private static final String ENGINE_LOG = "Rule engine: Apache KIE evaluates the DMN rules inside the Ivy Engine.";

  private static volatile boolean logged;

  private Engines() {}

  public static RuleEngineClient client() {
    var client = RuleEngineClient.builder().engine(JitDmnEngine.instance()).build();
    log();
    return client;
  }

  private static void log() {
    if (logged) {
      return;
    }
    try {
      Ivy.log().info(ENGINE_LOG);
      logged = true;
    } catch (RuntimeException ex) {
      // no Ivy log outside of a request
    }
  }
}
