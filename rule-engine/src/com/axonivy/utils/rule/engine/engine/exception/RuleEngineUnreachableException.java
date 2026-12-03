package com.axonivy.utils.rule.engine.engine.exception;

/**
 * No DMN engine answers: the external engine at <code>RuleEngine.Url</code> is not reachable, or the application has
 * neither the project rule-engine-jit nor a URL of an external engine.
 */
public class RuleEngineUnreachableException extends RuleEngineException {

  private static final long serialVersionUID = 1L;

  public RuleEngineUnreachableException(String message, Throwable cause) {
    super(message, cause);
  }
}
