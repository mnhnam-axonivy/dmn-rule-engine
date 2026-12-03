package com.axonivy.utils.rule.engine.engine.internal;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.axonivy.utils.rule.engine.RuleEngineConfig;
import com.axonivy.utils.rule.engine.engine.DmnEngine;
import com.axonivy.utils.rule.engine.engine.EngineKind;
import com.axonivy.utils.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineUnreachableException;

import ch.ivyteam.ivy.environment.Ivy;

/**
 * Finds the DMN engine of the application, see {@link EngineKind}: the JIT executor of the project rule-engine-jit if
 * the application has it, else the external engine at <code>RuleEngine.Url</code>, which tells what it is. What an
 * external engine is, is asked again after a while: another engine may answer at the same URL.
 */
public final class Engines {

  private interface Errors {
    String NO_ENGINE = "The application has no DMN engine: deploy the project " + JitProject.NAME + " with it, or set "
        + "the variable " + RuleEngineConfig.Var.URL + " to the URL of an external DMN engine.";
  }

  private interface Logs {
    String ENGINE = "Rule engine: the rules are evaluated by %s%s.";
    String EDITABLE = ", they can be edited at runtime";
    String NOT_EDITABLE = ", they cannot be changed at runtime";
    String URL_NOT_USED = "; the variable " + RuleEngineConfig.Var.URL + " is not used";
  }

  /** How long what an engine is stays known, in milliseconds. */
  private static final long KIND_KNOWN_FOR = 60_000;

  private record Known(EngineKind kind, long since) {}

  private static final Map<String, Known> KINDS = new ConcurrentHashMap<>();
  private static volatile String logged;

  private Engines() {}

  /**
   * @throws RuleEngineUnreachableException if the application has no rule-engine-jit and no external engine answers at
   *           RuleEngine.Url, or the variable is not set
   */
  public static RuleEngineClient client(RuleEngineConfig config) {
    Optional<DmnEngine> internal = JitProject.engine();
    if (internal.isPresent()) {
      var client = RuleEngineClient.builder().engine(internal.get()).kind(EngineKind.INTERNAL_JIT)
          .timeout(config.timeout()).build();
      log(client, config.url() == null ? "" : Logs.URL_NOT_USED);
      return client;
    }
    return external(config);
  }

  /**
   * @return the external engine at the URL of the configuration, whether the application has rule-engine-jit or not
   * @throws RuleEngineUnreachableException if the URL is not set or nobody answers there
   */
  public static RuleEngineClient external(RuleEngineConfig config) {
    String url = config.url();
    if (url == null || url.isBlank()) {
      throw new RuleEngineUnreachableException(Errors.NO_ENGINE, null);
    }
    var calls = new RemoteCalls(url, config.timeout());
    EngineKind kind = kind(calls);
    var builder = RuleEngineClient.builder().kind(kind).url(calls.url()).timeout(config.timeout());
    var client = kind == EngineKind.EXTERNAL_JIT
        ? builder.engine(new RemoteJitEngine(calls)).build()
        : builder.decisionService(new RemoteDecisionService(calls)).build();
    log(client, "");
    return client;
  }

  /** Forgets what the engines are, so the next call asks them again. */
  public static void forget() {
    KINDS.clear();
    JitProject.forget();
    logged = null;
  }

  private static EngineKind kind(RemoteCalls calls) {
    long now = System.currentTimeMillis();
    Known known = KINDS.get(calls.url());
    if (known != null && now - known.since() < KIND_KNOWN_FOR) {
      return known.kind();
    }
    EngineKind kind = calls.kind();
    KINDS.put(calls.url(), new Known(kind, now));
    return kind;
  }

  /** Once per engine, so the Runtime Log tells which engine evaluates the rules. */
  private static void log(RuleEngineClient client, String remark) {
    String description = client.description();
    if (description.equals(logged)) {
      return;
    }
    logged = description;
    try {
      Ivy.log().info(Logs.ENGINE.formatted(description, (client.editable() ? Logs.EDITABLE : Logs.NOT_EDITABLE) + remark));
    } catch (RuntimeException ex) {
      // no log outside of the engine
    }
  }
}
