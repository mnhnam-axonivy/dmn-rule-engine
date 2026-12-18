package com.axonivy.utils.dmn.rule.engine.engine;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.apache.commons.lang3.StringUtils;

import com.axonivy.utils.dmn.rule.engine.engine.entity.DmnMessage;
import com.axonivy.utils.dmn.rule.engine.engine.exception.RuleEngineException;

public class RuleEngineClient {

  private interface Errors {
    String FAILED = "The DMN engine failed: %s";
    String NO_ENGINE = "A client needs a DMN engine.";
  }

  private final DmnEngine engine;

  private RuleEngineClient(Builder builder) {
    if (builder.engine == null) {
      throw new IllegalStateException(Errors.NO_ENGINE);
    }
    this.engine = builder.engine;
  }

  public static Builder builder() {
    return new Builder();
  }

  public List<DmnMessage> validate(String dmn) {
    return call(() -> engine.validate(dmn == null ? "" : dmn));
  }

  public DmnResult evaluate(String dmn, Map<String, Object> input) {
    return call(() -> engine.evaluate(dmn, input == null ? Map.of() : input));
  }

  private static <T> T call(Supplier<T> call) {
    try {
      return call.get();
    } catch (RuleEngineException ex) {
      throw ex;
    } catch (RuntimeException ex) {
      var reason = StringUtils.defaultIfBlank(ex.getMessage(), ex.toString());
      throw new RuleEngineException(Errors.FAILED.formatted(reason), ex);
    }
  }

  public static final class Builder {

    private DmnEngine engine;

    private Builder() {}

    public Builder engine(DmnEngine engine) {
      this.engine = engine;
      return this;
    }

    public RuleEngineClient build() {
      return new RuleEngineClient(this);
    }
  }
}
