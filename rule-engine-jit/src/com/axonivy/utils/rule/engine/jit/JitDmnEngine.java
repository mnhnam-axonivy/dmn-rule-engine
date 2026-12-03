package com.axonivy.utils.rule.engine.jit;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.api.core.DMNModel;
import org.kie.dmn.api.core.DMNRuntime;
import org.kie.dmn.core.compiler.profiles.ExtendedDMNProfile;
import org.kie.dmn.core.internal.utils.DMNRuntimeBuilder;
import org.kie.dmn.core.internal.utils.DynamicDMNContextBuilder;
import org.kie.dmn.validation.DMNValidator;
import org.kie.dmn.validation.DMNValidator.Validation;
import org.kie.dmn.validation.DMNValidatorFactory;
import org.kie.internal.io.ResourceFactory;

import com.axonivy.utils.rule.engine.dmn.internal.DmnHash;
import com.axonivy.utils.rule.engine.engine.DmnEngine;
import com.axonivy.utils.rule.engine.engine.DmnResult;
import com.axonivy.utils.rule.engine.engine.entity.Message;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;

/**
 * The DMN engine of the Kogito JIT executor (Apache KIE) in this JVM. Like the executor, it evaluates all decisions of
 * the DMN file each call carries, and it checks a file as its <code>/jitdmn/validate</code> does. Unlike the
 * executor, it keeps the files it compiled, by their content: a version is compiled once, not with every call.
 *
 * <p>The connector finds it in the application by the callable sub process <code>RuleEngineJit/ruleEngineJit()</code>
 * of this project, which answers {@link #instance()}.</p>
 */
public final class JitDmnEngine implements DmnEngine {

  private interface Errors {
    String UNREADABLE_MODEL = "The DMN engine cannot read the model: %s";
  }

  /** How many compiled files are kept: the versions that are evaluated, the oldest unused one goes first. */
  private static final int COMPILED_FILES = 64;

  private static final JitDmnEngine INSTANCE = new JitDmnEngine();

  private record Compiled(DMNRuntime runtime, DMNModel model) {}

  /** Created on first use, inside {@link #inEngine(Supplier)}. */
  private static final class Validator {
    static final DMNValidator INSTANCE = DMNValidatorFactory.newValidator(List.of(new ExtendedDMNProfile()));
  }

  /** The compiled files by the fingerprint of their content; access in order, so the least used one is removed. */
  private final Map<String, Compiled> compiled = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
    private static final long serialVersionUID = 1L;

    @Override
    protected boolean removeEldestEntry(Map.Entry<String, Compiled> eldest) {
      return size() > COMPILED_FILES;
    }
  });

  private JitDmnEngine() {}

  /** @return the engine of this project, with the files it compiled */
  public static JitDmnEngine instance() {
    return INSTANCE;
  }

  @Override
  public List<Message> validate(String dmn) {
    return inEngine(() -> DmnMessages.of(Validator.INSTANCE.validate(new StringReader(dmn == null ? "" : dmn),
        Validation.VALIDATE_SCHEMA, Validation.VALIDATE_MODEL, Validation.VALIDATE_COMPILATION,
        Validation.ANALYZE_DECISION_TABLE)));
  }

  @Override
  public DmnResult evaluate(String dmn, Map<String, Object> input) {
    return inEngine(() -> {
      Compiled model = compiled(dmn);
      var context = new DynamicDMNContextBuilder(model.runtime().newContext(), model.model())
          .populateContextWith(input);
      return DmnResults.of(model.runtime().evaluateAll(model.model(), context));
    });
  }

  /** A file that cannot be compiled is not kept: its next call fails the same way. */
  private Compiled compiled(String dmn) {
    String fingerprint = DmnHash.of(dmn == null ? "" : dmn);
    Compiled known = compiled.get(fingerprint);
    if (known != null) {
      return known;
    }
    Compiled fresh = compile(dmn);
    compiled.put(fingerprint, fresh);
    return fresh;
  }

  private static Compiled compile(String dmn) {
    try {
      var resource = ResourceFactory.newReaderResource(new StringReader(dmn == null ? "" : dmn),
          StandardCharsets.UTF_8.name());
      DMNRuntime runtime = DMNRuntimeBuilder.fromDefaults().buildConfiguration().fromResources(List.of(resource))
          .getOrElseThrow(ex -> new IllegalStateException(ex.getMessage(), ex));
      DMNModel model = runtime.getModels().get(0);
      if (model.hasErrors()) {
        throw new IllegalStateException(model.getMessages(DMNMessage.Severity.ERROR).stream()
            .map(DMNMessage::getText).collect(Collectors.joining(", ")));
      }
      return new Compiled(runtime, model);
    } catch (RuntimeException ex) {
      throw RuleEngineApiException.badRequest(RuleEngineApiException.INVALID_MODEL,
          Errors.UNREADABLE_MODEL.formatted(DmnMessages.readable(ex.getMessage())), null, ex);
    }
  }

  /**
   * The DMN engine finds its services through the context class loader: the one of this project, which holds the
   * jars of the engine.
   */
  private static <T> T inEngine(Supplier<T> call) {
    var thread = Thread.currentThread();
    var previous = thread.getContextClassLoader();
    thread.setContextClassLoader(JitDmnEngine.class.getClassLoader());
    try {
      return call.get();
    } finally {
      thread.setContextClassLoader(previous);
    }
  }
}
