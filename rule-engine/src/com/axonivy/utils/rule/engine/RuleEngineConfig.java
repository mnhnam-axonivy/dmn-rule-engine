package com.axonivy.utils.rule.engine;

import java.time.Duration;

import com.axonivy.utils.rule.engine.utils.IvyVar;

/**
 * The settings of the rule engine connector, read from the variables <code>RuleEngine.*</code>.
 *
 * @param timeout how long a call to the DMN engine may take
 * @param url the URL of an external DMN engine, used if the application has no project rule-engine-jit; null if not
 *          set
 */
public record RuleEngineConfig(
    Duration timeout,
    String url) {

  public interface Var {
    String URL = "RuleEngine.Url";
    String TIMEOUT_SECONDS = "RuleEngine.TimeoutSeconds";
  }

  private static final double DEFAULT_TIMEOUT_SECONDS = 10;

  public static RuleEngineConfig fromVariables() {
    double timeoutSeconds = IvyVar.decimal(Var.TIMEOUT_SECONDS, DEFAULT_TIMEOUT_SECONDS);
    return new RuleEngineConfig(seconds(timeoutSeconds <= 0 ? DEFAULT_TIMEOUT_SECONDS : timeoutSeconds),
        IvyVar.text(Var.URL));
  }

  public static Duration seconds(Number seconds) {
    return Duration.ofMillis(Math.max(1, Math.round(seconds.doubleValue() * 1000)));
  }
}
