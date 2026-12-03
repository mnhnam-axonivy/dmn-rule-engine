package com.axonivy.utils.rule.engine.engine.internal;

import java.util.Map;

import com.axonivy.utils.rule.engine.engine.DecisionService;
import com.axonivy.utils.rule.engine.engine.DmnResult;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;

import jakarta.ws.rs.client.Entity;

/**
 * A decision service of Apache KIE, built from .dmn files with its Quarkus extension: each model has the endpoint
 * <code>POST /{model}/dmnresult</code>, named by the attribute <code>name</code> of its definitions, which takes the
 * input of its decisions.
 */
public final class RemoteDecisionService implements DecisionService {

  private interface Errors {
    String NO_MODEL = "The DMN engine at %s holds no model '%s': build it with the .dmn file of the project.";
  }

  private static final int NOT_FOUND = 404;

  private final RemoteCalls calls;

  public RemoteDecisionService(RemoteCalls calls) {
    this.calls = calls;
  }

  /** @throws RuleEngineApiException MODEL_NOT_FOUND if the service does not hold the model */
  @Override
  public DmnResult evaluate(String model, Map<String, Object> input) {
    var body = Entity.json(input == null ? Map.of() : input);
    try {
      return KieJson.toResult(calls.call(() -> calls.request(calls.target(model, RemoteCalls.Paths.MODEL_RESULT))
          .post(body, KieJson.Result.class)));
    } catch (RuleEngineApiException ex) {
      if (ex.statusCode() == NOT_FOUND) {
        throw RuleEngineApiException.notFound(RuleEngineApiException.MODEL_NOT_FOUND,
            Errors.NO_MODEL.formatted(calls.url(), model));
      }
      throw ex;
    }
  }
}
