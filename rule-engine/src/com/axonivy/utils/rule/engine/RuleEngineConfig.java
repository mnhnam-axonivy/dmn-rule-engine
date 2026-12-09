package com.axonivy.utils.rule.engine;

import java.time.Duration;

import com.axonivy.utils.rule.engine.utils.IvyVar;

/** @param timeout how long the DMN engine may take for a call */
public record RuleEngineConfig(Duration timeout) {

  public interface Var {
    String TIMEOUT_SECONDS = "RuleEngine.TimeoutSeconds";
  }

  private static final double DEFAULT_TIMEOUT_SECONDS = 10;

  public static RuleEngineConfig fromVariables() {
    double timeoutSeconds = IvyVar.decimal(Var.TIMEOUT_SECONDS, DEFAULT_TIMEOUT_SECONDS);
    return new RuleEngineConfig(seconds(timeoutSeconds <= 0 ? DEFAULT_TIMEOUT_SECONDS : timeoutSeconds));
  }

  public static Duration seconds(Number seconds) {
    return Duration.ofMillis(Math.max(1, Math.round(seconds.doubleValue() * 1000)));
  }
}
