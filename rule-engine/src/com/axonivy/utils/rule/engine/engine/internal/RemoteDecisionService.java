package com.axonivy.utils.rule.engine.engine.internal;

import java.util.Map;

import com.axonivy.utils.rule.engine.engine.DecisionService;
import com.axonivy.utils.rule.engine.engine.DmnResult;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;

import jakarta.ws.rs.client.Entity;

/** A KIE decision service on Quarkus: <code>POST /{model}/dmnresult</code>, by the definitions name of the model. */
public final class RemoteDecisionService implements DecisionService {

  private interface Errors {
    String NO_MODEL = "The DMN engine at %s holds no model '%s': build it with the .dmn file of the project.";
  }

  private static final int NOT_FOUND = 404;

  private final RemoteCalls calls;

  public RemoteDecisionService(RemoteCalls calls) {
    this.calls = calls;
  }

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
