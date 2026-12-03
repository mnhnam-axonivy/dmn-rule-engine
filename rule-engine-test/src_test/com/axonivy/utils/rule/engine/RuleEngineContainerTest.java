package com.axonivy.utils.rule.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.axonivy.utils.rule.engine.demo.Invoice;
import com.axonivy.utils.rule.engine.demo.InvoiceSamples;
import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles;
import com.axonivy.utils.rule.engine.engine.EngineKind;
import com.axonivy.utils.rule.engine.engine.RuleEngineClient;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;
import com.axonivy.utils.rule.engine.engine.internal.Engines;
import com.axonivy.utils.rule.engine.engine.internal.RemoteCalls;
import com.axonivy.utils.rule.engine.engine.internal.RemoteDecisionService;
import com.axonivy.utils.rule.engine.program.internal.RuleTaskExecutor;
import com.axonivy.utils.rule.engine.test.mock.MockDmnEngine;
import com.axonivy.utils.rule.engine.test.mock.TestStore;

import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.bpm.engine.client.BpmClient;
import ch.ivyteam.ivy.bpm.exec.client.IvyProcessTest;

/**
 * Against the DMN engines of docker-examples, which hold the model invoice-discount of the demo. Start them, then:
 * <code>RULE_ENGINE_CONTAINERS=true mvn verify</code>. Their URLs are RULE_ENGINE_JIT_URL and RULE_ENGINE_DMN_URL,
 * by default those of the compose files.
 */
@IvyProcessTest
@EnabledIfEnvironmentVariable(named = "RULE_ENGINE_CONTAINERS", matches = "true")
class RuleEngineContainerTest {

  private static final String JIT_URL = url("RULE_ENGINE_JIT_URL", "http://localhost:8090");
  private static final String DMN_URL = url("RULE_ENGINE_DMN_URL", "http://localhost:8091");
  private static final Duration TIMEOUT = Duration.ofSeconds(20);
  private static final Map<String, Object> GOLD = Map.of("customerTier", "Gold", "orderAmount", 1500);

  @BeforeEach
  void setup() {
    Engines.forget();
    TestStore.clear();
  }

  @AfterEach
  void engineOfTheTests() {
    MockDmnEngine.reset();
  }

  private static String url(String variable, String fallback) {
    String url = System.getenv(variable);
    return url == null || url.isBlank() ? fallback : url;
  }

  private static RuleEngineClient external(String url) {
    return Engines.external(new RuleEngineConfig(TIMEOUT, url));
  }

  @Test
  void jitExecutor_isFound_andChecksAndEvaluatesTheFile() {
    RuleEngineClient client = external(JIT_URL);
    String dmn = ProjectDmnFiles.load(ProjectDmnFiles.find(Project.current(), "invoice-discount").orElseThrow()).content();

    assertThat(client.kind()).isEqualTo(EngineKind.EXTERNAL_JIT);
    assertThat(client.validate(dmn).valid()).isTrue();
    assertThat(client.evaluate(dmn, GOLD).decision("discount").orElseThrow().result())
        .isEqualTo(Map.of("discountPercent", 5, "discountReason", "Gold customer"));
  }

  @Test
  void dmnEngine_isFound_andEvaluatesTheModelItHolds() {
    RuleEngineClient client = external(DMN_URL);

    assertThat(client.kind()).isEqualTo(EngineKind.EXTERNAL_RUNTIME);
    assertThat(client.evaluateModel("invoice-discount", GOLD).decision("discount").orElseThrow().result())
        .isEqualTo(Map.of("discountPercent", 5, "discountReason", "Gold customer"));
    assertThatThrownBy(() -> client.evaluateModel("no-such-model", GOLD))
        .isInstanceOfSatisfying(RuleEngineApiException.class,
            ex -> assertThat(ex.code()).isEqualTo(RuleEngineApiException.MODEL_NOT_FOUND));
  }

  /** The demo with the DMN engine: its Business Rule Task calls the model the container holds. */
  @Test
  void demoInvoice_isDecidedByTheDmnEngine(BpmClient client) {
    RuleEngine.decisionService(new RemoteDecisionService(new RemoteCalls(DMN_URL, TIMEOUT)));

    var execution = TestInvoicePricing.execute(client, InvoiceSamples.standard());
    Invoice invoice = execution.subResult().param("invoice", Invoice.class);

    assertThat(execution.subResult().param("errorMessage", String.class)).isNullOrEmpty();
    assertThat(invoice.getDiscountPercent()).isEqualByComparingTo("2");
    assertThat(invoice.getDiscountReason()).isEqualTo("Silver customer");
    assertThat(execution.workflow().activeCase().customFields()
        .stringField(RuleTaskExecutor.VERSION_FIELD_PREFIX + "invoice-discount").getOrNull())
        .isEqualTo(RuleTaskExecutor.DEPLOYED);
  }
}
