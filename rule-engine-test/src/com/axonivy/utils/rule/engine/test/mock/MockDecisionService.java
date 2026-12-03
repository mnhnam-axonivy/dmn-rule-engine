package com.axonivy.utils.rule.engine.test.mock;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import com.axonivy.utils.rule.engine.RuleEngine;
import com.axonivy.utils.rule.engine.engine.DecisionService;
import com.axonivy.utils.rule.engine.engine.DmnResult;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;

import ch.ivyteam.ivy.environment.Ivy;
import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stand-in for a decision service of Apache KIE, which holds its models: in place of the DMN engine of the connector
 * ({@link #reset()}), and over HTTP at {@link #url()}, with the endpoint <code>POST /{model}/dmnresult</code> and no
 * <code>/jitdmn</code>. Unless a test says otherwise, every model has the decision named like it, which succeeds
 * without a result.
 */
@Path(MockDecisionService.PATH)
@PermitAll // the connector calls without an Ivy session
public class MockDecisionService implements DecisionService {

  public static final String PATH = "decisionServiceMock";
  private static final MockDecisionService INSTANCE = new MockDecisionService();
  private static final ObjectMapper MAPPER = JsonMapper.builder().build();
  private static final String NO_MODEL = "The DMN engine holds no model '%s'";

  /** @param model the name of the model the connector asked for */
  public record Call(String model, JsonNode input) {}

  private static final List<Call> CALLS = new CopyOnWriteArrayList<>();
  private static volatile Function<Call, String> evaluate = MockDecisionService::decisionNamedLikeItsModel;

  /** Puts the stand-in in place of the DMN engine of the connector, with its default answer and without calls. */
  public static void reset() {
    CALLS.clear();
    evaluate = MockDecisionService::decisionNamedLikeItsModel;
    RuleEngine.decisionService(INSTANCE);
  }

  /** @param handler answers with the JSON of the result, e.g. {@link MockDmnEngine#results(String)}; null: no model */
  public static void onEvaluate(Function<Call, String> handler) {
    evaluate = handler;
  }

  public static List<Call> calls() {
    return List.copyOf(CALLS);
  }

  /** @return the URL of the stand-in, to be used as RuleEngine.Url */
  public static String url() {
    return Ivy.rest().client(PATH).getUri().toASCIIString();
  }

  @Override
  public DmnResult evaluate(String model, Map<String, Object> input) {
    String answer = answer(model, MAPPER.readTree(MAPPER.writeValueAsString(input)));
    if (answer == null) {
      throw RuleEngineApiException.notFound(RuleEngineApiException.MODEL_NOT_FOUND, NO_MODEL.formatted(model));
    }
    return MockDmnEngine.result(answer);
  }

  @POST
  @Path("{model}/dmnresult")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response evaluate(@PathParam("model") String model, String body) {
    String answer = answer(model, MAPPER.readTree(body));
    if (answer == null) {
      return Response.status(Response.Status.NOT_FOUND).type(MediaType.TEXT_HTML)
          .entity("<html><body><h1>Resource not found</h1></body></html>").build();
    }
    return Response.ok(answer, MediaType.APPLICATION_JSON).build();
  }

  private static String answer(String model, JsonNode input) {
    var call = new Call(model, input);
    CALLS.add(call);
    return evaluate.apply(call);
  }

  private static String decisionNamedLikeItsModel(Call call) {
    return MockDmnEngine.results("{\"" + call.model() + "\":null}");
  }
}
