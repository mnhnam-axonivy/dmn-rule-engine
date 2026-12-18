package com.axonivy.utils.dmn.rule.engine.engine.exception;

public class RuleEngineException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public enum ErrorCode {
    INVALID_MODEL
  }

  private final ErrorCode code;

  public RuleEngineException(String message) {
    this(null, message, null);
  }

  public RuleEngineException(String message, Throwable cause) {
    this(null, message, cause);
  }

  public RuleEngineException(ErrorCode code, String message, Throwable cause) {
    super(message, cause);
    this.code = code;
  }

  /** @return null for a failure without a code */
  public ErrorCode code() {
    return code;
  }
}
