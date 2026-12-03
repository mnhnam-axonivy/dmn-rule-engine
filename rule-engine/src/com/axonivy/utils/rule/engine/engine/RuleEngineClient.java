package com.axonivy.utils.rule.engine.engine;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.commons.lang3.StringUtils;

import com.axonivy.utils.rule.engine.engine.entity.Message;
import com.axonivy.utils.rule.engine.engine.entity.ValidationResult;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineException;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineTimeoutException;

/**
 * The DMN engine of the connector, see {@link EngineKind}. A JIT executor ({@link DmnEngine}) checks and evaluates the
 * DMN file each call carries; a decision service ({@link DecisionService}) evaluates the models it holds, by their
 * names. A call that takes longer than the timeout fails with a {@link RuleEngineTimeoutException}.
 */
public class RuleEngineClient {

  private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

  private interface Errors {
    String TIMEOUT = "The DMN engine did not answer within %d ms.";
    String ABORTED = "The call to the DMN engine was aborted.";
    String FAILED = "The DMN engine failed: %s";
    String NOT_EDITABLE = "The rules cannot be checked, stored or activated at runtime: %s holds its models. Change "
        + "the .dmn file of the project and build the DMN engine again.";
    String NO_FILES = "%s evaluates DMN files, not models by name.";
    String NO_ENGINE = "A client needs a DMN engine or a decision service.";
  }

  private static final ExecutorService CALLS = Executors.newCachedThreadPool(Thread.ofPlatform()
      .name("rule-engine-dmn-", 1)
      .daemon()
      .factory());

  private final EngineKind kind;
  private final String url;
  private final DmnEngine engine;
  private final DecisionService decisionService;
  private final Duration timeout;

  private RuleEngineClient(Builder builder) {
    if ((builder.engine == null) == (builder.decisionService == null)) {
      throw new IllegalStateException(Errors.NO_ENGINE);
    }
    this.engine = builder.engine;
    this.decisionService = builder.decisionService;
    this.kind = builder.kind != null ? builder.kind : engine != null ? EngineKind.INTERNAL_JIT : EngineKind.EXTERNAL_RUNTIME;
    this.url = builder.url;
    this.timeout = builder.timeout == null ? DEFAULT_TIMEOUT : builder.timeout;
  }

  public static Builder builder() {
    return new Builder();
  }

  public EngineKind kind() {
    return kind;
  }

  /** @return whether the rules can be checked, stored as versions and activated at runtime: with a JIT executor */
  public boolean editable() {
    return engine != null;
  }

  /** @return the URL of an external engine; null for the internal one */
  public String url() {
    return url;
  }

  /** @return e.g. <code>the DMN engine at http://localhost:8091</code> */
  public String description() {
    return kind.describe(url);
  }

  /** @throws RuleEngineApiException NOT_EDITABLE if the engine is a decision service */
  public ValidationResult validate(String dmn) {
    DmnEngine jit = jitEngine();
    var messages = call(() -> jit.validate(dmn == null ? "" : dmn));
    return new ValidationResult(messages.stream().noneMatch(Message::isError), messages);
  }

  /**
   * @throws RuleEngineApiException INVALID_MODEL if the engine cannot read the DMN file; NOT_EDITABLE if the engine is
   *           a decision service
   */
  public DmnResult evaluate(String dmn, Map<String, Object> input) {
    DmnEngine jit = jitEngine();
    return call(() -> jit.evaluate(dmn, input == null ? Map.of() : input));
  }

  /**
   * @param model the name of the model as its file declares it, see {@link DecisionService#evaluate}
   * @throws IllegalStateException if the engine is a JIT executor, which evaluates DMN files
   */
  public DmnResult evaluateModel(String model, Map<String, Object> input) {
    if (decisionService == null) {
      throw new IllegalStateException(Errors.NO_FILES.formatted(StringUtils.capitalize(description())));
    }
    return call(() -> decisionService.evaluate(model, input == null ? Map.of() : input));
  }

  /** @throws RuleEngineApiException NOT_EDITABLE if the engine is a decision service */
  public void requireEditable() {
    jitEngine();
  }

  private DmnEngine jitEngine() {
    if (engine == null) {
      throw RuleEngineApiException.conflict(RuleEngineApiException.NOT_EDITABLE, Errors.NOT_EDITABLE.formatted(description()));
    }
    return engine;
  }

  /**
   * An external engine is called in this thread, where the REST client of Axon Ivy works, with the timeouts of the
   * connection; the internal one in a thread of its own, which is given up after the timeout.
   */
  private <T> T call(Callable<T> call) {
    if (kind.external()) {
      return direct(call);
    }
    Future<T> future = CALLS.submit(call);
    try {
      return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException ex) {
      future.cancel(true);
      throw new RuleEngineTimeoutException(Errors.TIMEOUT.formatted(timeout.toMillis()), ex);
    } catch (InterruptedException ex) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new RuleEngineTimeoutException(Errors.ABORTED, ex);
    } catch (ExecutionException ex) {
      if (ex.getCause() instanceof RuleEngineException known) {
        throw known;
      }
      Throwable cause = ex.getCause();
      throw new RuleEngineException(Errors.FAILED.formatted(StringUtils.defaultIfBlank(cause.getMessage(), cause.toString())),
          cause);
    }
  }

  private static <T> T direct(Callable<T> call) {
    try {
      return call.call();
    } catch (RuleEngineException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new RuleEngineException(Errors.FAILED.formatted(StringUtils.defaultIfBlank(ex.getMessage(), ex.toString())), ex);
    }
  }

  public static final class Builder {

    private EngineKind kind;
    private String url;
    private DmnEngine engine;
    private DecisionService decisionService;
    private Duration timeout;

    private Builder() {}

    /** @param engine a JIT executor, which checks and evaluates DMN files */
    public Builder engine(DmnEngine engine) {
      this.engine = engine;
      return this;
    }

    /** @param decisionService a DMN engine that holds its models */
    public Builder decisionService(DecisionService decisionService) {
      this.decisionService = decisionService;
      return this;
    }

    /** @param kind what the engine is; by default the internal JIT executor, or an external decision service */
    public Builder kind(EngineKind kind) {
      this.kind = kind;
      return this;
    }

    /** @param url the URL of an external engine */
    public Builder url(String url) {
      this.url = url;
      return this;
    }

    public Builder timeout(Duration timeout) {
      this.timeout = timeout;
      return this;
    }

    public RuleEngineClient build() {
      return new RuleEngineClient(this);
    }
  }
}
