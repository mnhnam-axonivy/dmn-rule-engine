package com.axonivy.utils.rule.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.axonivy.utils.rule.engine.demo.DiscountTable;
import com.axonivy.utils.rule.engine.demo.Invoice;
import com.axonivy.utils.rule.engine.demo.InvoiceSamples;
import com.axonivy.utils.rule.engine.dmn.ProjectDmnFiles;
import com.axonivy.utils.rule.engine.engine.entity.Message;
import com.axonivy.utils.rule.engine.engine.exception.RuleEngineApiException;
import com.axonivy.utils.rule.engine.portal.RuleManagement;
import com.axonivy.utils.rule.engine.test.Recommendation;
import com.axonivy.utils.rule.engine.test.TestData;
import com.axonivy.utils.rule.engine.test.mock.TestStore;
import com.axonivy.utils.rule.engine.version.ModelDeployer;
import com.axonivy.utils.rule.engine.version.VersionStore;
import com.axonivy.utils.rule.engine.version.entity.ModelVersion;
import com.axonivy.utils.rule.engine.version.entity.RegisterVersionRequest;
import com.axonivy.utils.rule.engine.version.entity.VersionSource;
import com.axonivy.utils.rule.engine.version.entity.VersionStatus;

import ch.ivyteam.ivy.application.project.Project;
import ch.ivyteam.ivy.bpm.engine.client.BpmClient;
import ch.ivyteam.ivy.bpm.exec.client.IvyProcessTest;
import ch.ivyteam.ivy.scripting.objects.Date;

/** End to end with the KIE engine of rule-engine-jit and dmn/invoice-discount.dmn of the demo. */
@IvyProcessTest
class RuleEngineJitTest {

  private static final String DEMO = DiscountTable.MODEL;
  /** The Silver discount in dmn/invoice-discount.dmn, whatever its formatting. */
  private static final Pattern SILVER =
      Pattern.compile("(?<=<outputEntry id=\"_discount_rule_6_out_1\">\\s{0,40}<text>)2(?=</text>)");

  @BeforeEach
  public void setup() {
    RuleEngine.engine(null);
    TestStore.clear();
    ProjectDmnFiles.refresh();
  }

  @Test
  void demoInvoice_isDecidedByTheTable(BpmClient client) {
    var execution = TestInvoicePricing.execute(client, InvoiceSamples.standard());
    Invoice invoice = execution.subResult().param("invoice", Invoice.class);

    assertThat(execution.subResult().param("errorMessage", String.class)).isNullOrEmpty();
    assertThat(invoice.getOrderAmount()).isEqualByComparingTo("9200.00");
    assertThat(invoice.getDiscountPercent()).isEqualByComparingTo("2");
    assertThat(invoice.getDiscountReason()).isEqualTo("Silver customer");
    assertThat(invoice.getDiscountAmount()).isEqualByComparingTo("184.00");
    assertThat(invoice.getTotal()).isEqualByComparingTo("9016.00");

    Integer decided = TestBusinessRuleTask.decidedBy(execution, DEMO);
    assertThat(decided).as("the version that decided is stored on the case").isNotNull().isPositive();
    var version = RuleEngine.versions(DEMO).stream().filter(ModelVersion::isActive).findFirst().orElseThrow();
    assertThat(version.version()).isEqualTo(decided);
    assertThat(version.source()).as("stored from the project on its first use").isEqualTo(VersionSource.PROJECT);
    assertThat(version.author()).as("the application and its version").matches(".+ v\\d+");
    assertThat(version.description()).contains("rule-engine-demo");
    assertThat(DiscountTable.of(decided).matching(invoice)).as("the rule the page marks").isEqualTo(6);
  }

  @Test
  void demoInvoice_otherTier_otherRule(BpmClient client) {
    assertThat(discount(client, "Standard", 4)).isEqualTo("0 No discount 9200.00");
    assertThat(discount(client, "Gold", 4)).isEqualTo("5 Gold customer 8740.00");
    assertThat(discount(client, "Platinum", 4)).isEqualTo("8 Platinum customer 8464.00");
    assertThat(discount(client, "Silver", 5)).as("a fifth laptop: 10,400").isEqualTo("4 Silver, order of 10,000 or more 9984.00");
    assertThat(discount(client, "Gold", 5)).isEqualTo("8 Gold, order of 10,000 or more 9568.00");
  }

  /** No process maps the new input, so the version cannot go live. */
  @Test
  @SuppressWarnings("unchecked")
  void inputAddedInThePortal_staysADraft(BpmClient client) throws IOException {
    TestData before = TestBusinessRuleTask.run(client, "demoDiscount", TestBusinessRuleTask.sampleData());
    assertThat(before.getErrorMessage()).isNull();
    assertThat(before.getDiscount().intValue()).as("Silver, 1500: every large purchase").isEqualTo(10);

    String withSegment = Files.readString(Project.current().directory()
        .resolve("src_test/com/axonivy/utils/rule/engine/scenario/discount-portal.dmn.xml"));
    var saved = RuleManagement.save("discount", withSegment, "admin", "Customers of the segment GOLD", true);
    assertThat(saved.error()).as("the DMN engine refused the model").isNull();
    var version = (Map<String, Object>) saved.result();
    assertThat(version).containsEntry("status", "DRAFT").containsEntry("source", "PORTAL");
    assertThat((List<String>) version.get("fieldChanges")).contains("the decision 'discount' has the new input 'segment'");

    TestData after = TestBusinessRuleTask.run(client, "demoDiscount", TestBusinessRuleTask.sampleData());
    assertThat(after.getDiscount().intValue()).as("decided by the version of the project").isEqualTo(10);
  }

  /** dmn-generator.test.ts of rule-engine-vscode checks that the generator still writes these files. */
  private static String newDmnRuleFile(String name) throws IOException {
    return Files.readString(Project.current().directory().getParent()
        .resolve("rule-engine-vscode/extension/src/dmn/fixtures").resolve(name));
  }

  /** With a rule that reads every type: dates, times, nested data classes and lists. */
  @Test
  void generatedDmn_runsInTheBusinessRuleTask(BpmClient client) throws IOException {
    String generated = newDmnRuleFile("generated-rule.dmn");
    String dmn = withOutput(withOutput(withOutput(generated,
        1, "testData.customer.name + \", \" + testData.customer.address.city + \", \" + string(count(testData.customer.tags))"
            + " + \" tags, \" + testData.positions[2].city + \", opens \" + string(testData.openingTime)"),
        2, "testData.amount + count(testData.labels) + (if testData.customer.vip then 0.5 else 0)"),
        3, "date(testData.orderedAt) + duration(\"P30D\")")
        .replaceFirst("(<inputEntry id=\"_rule_input_13\">\\s*<text>)-(</text>)", "$1&gt;= date(&quot;2026-12-01&quot;)$2");
    assertThat(dmn).as("the rule of the test, in the place of the placeholder").doesNotContain("<text>null</text>")
        .contains("&gt;= date(&quot;2026-12-01&quot;)").isNotEqualTo(generated);
    assertThat(RuleEngine.client().validate(dmn).messages()).extracting(Message::severity).doesNotContain(Message.ERROR);
    ModelDeployer.register(RuleEngine.client(), VersionStore.current(), "generated-rule",
        RegisterVersionRequest.builder().content(dmn).source(VersionSource.API).build());

    TestData result = TestBusinessRuleTask.run(client, "generatedRule", TestBusinessRuleTask.typedData());

    assertThat(result.getErrorMessage()).isNull();
    Recommendation recommendation = result.getRecommendation();
    assertThat(recommendation.getProduct()).isEqualTo("Jane Doe, Zug, 2 tags, Bern, opens 08:00:00");
    assertThat(recommendation.getScore()).as("1500 + one label + 0.5 for a VIP").isEqualTo(1501.5);
    assertThat(recommendation.getValidUntil()).as("30 days after the day of in.orderedAt").isEqualTo(new Date(2027, 1, 14));
  }

  private static String withOutput(String dmn, int column, String expression) {
    String escaped = expression.replace("&", "&amp;").replace("\"", "&quot;").replace(">", "&gt;");
    return dmn.replaceFirst("(<outputEntry id=\"_rule_output_" + column + "\">\\s*<text>)[^<]*(</text>)",
        "$1" + java.util.regex.Matcher.quoteReplacement(escaped) + "$2");
  }

  @Test
  void generatedTemplate_runsInTheConnector() throws IOException {
    ModelDeployer.register(RuleEngine.client(), VersionStore.current(), "template-rule",
        RegisterVersionRequest.builder().content(newDmnRuleFile("template-rule.dmn")).source(VersionSource.API).build());
    var results = RuleEngine.evaluate("template-rule", "output", Map.of("input", "anything")).results();
    assertThat(results).as("the placeholder rule").containsEntry("output", "");
  }

  @Test
  void versionActivatedFromThePortal_isLiveAtOnce_andSurvivesRedeployment(BpmClient client) {
    var initialExecution = TestInvoicePricing.execute(client, InvoiceSamples.standard());
    assertThat(silverDiscount(initialExecution.subResult().param("invoice", Invoice.class))).isEqualTo(2);
    int projectVersion = TestBusinessRuleTask.decidedBy(initialExecution, DEMO);

    // a rule owner raises the discount of Silver customers
    String current = VersionStore.current().content(DEMO, projectVersion);
    String changed = SILVER.matcher(current).replaceFirst("3");
    assertThat(changed).isNotEqualTo(current);
    ModelVersion draft = RuleEngine.register(DEMO, changed, "rule.editor", "Silver customers get 3%");
    assertThat(draft.status()).isEqualTo(VersionStatus.DRAFT);
    assertThat(silverDiscount(client)).as("a draft is not live").isEqualTo(2);

    assertThat(RuleEngine.approve(DEMO, draft.version()).status()).isEqualTo(VersionStatus.APPROVED);
    ModelVersion active = RuleEngine.activate(DEMO, draft.version(), "rule.approver");
    assertThat(active.status()).isEqualTo(VersionStatus.ACTIVE);
    assertThat(active.activatedBy()).isEqualTo("rule.approver");

    var activationExecution = TestInvoicePricing.execute(client, InvoiceSamples.standard());
    Invoice afterActivation = activationExecution.subResult().param("invoice", Invoice.class);
    assertThat(silverDiscount(afterActivation)).as("live without restart or deployment").isEqualTo(3);
    assertThat(afterActivation.getTotal()).isEqualByComparingTo("8924.00");
    assertThat(TestBusinessRuleTask.decidedBy(activationExecution, DEMO)).isEqualTo(draft.version());
    assertThat(DiscountTable.of(draft.version()).rules().get(5).getOutputs()).as("the table the page shows")
        .containsExactly("3", "\"Silver customer\"");

    // redeployment
    ModelDeployer.reset();
    var deployed = RuleEngine.deploy(Project.current());
    assertThat(deployed).extracting(ModelVersion::model).contains(DEMO, "discount");
    assertThat(silverDiscount(client)).as("redeployment does not overwrite the version of the Portal").isEqualTo(3);

    // rollback
    ModelVersion rolledBack = RuleEngine.rollback(DEMO, "rule.approver");
    assertThat(rolledBack.version()).isEqualTo(projectVersion);
    assertThat(silverDiscount(client)).isEqualTo(2);
    assertThat(RuleEngine.versions(DEMO)).filteredOn(ModelVersion::isActive).hasSize(1);
  }

  @Test
  void versionWithEffectiveDate_goesLiveLater() {
    var store = VersionStore.current();
    String model = "effective-" + System.nanoTime();
    String dmn = ProjectDmnFiles.load(ProjectDmnFiles.find(Project.current(), "discount").orElseThrow()).content();
    ModelDeployer.register(RuleEngine.client(), store, model,
        RegisterVersionRequest.builder().content(dmn).source(VersionSource.API).build());
    ModelVersion later = ModelDeployer.register(RuleEngine.client(), store, model, RegisterVersionRequest.builder()
        .content(dmn.replace("<text>15</text>", "<text>30</text>"))
        .source(VersionSource.PORTAL)
        .effectiveDate(OffsetDateTime.now().plusSeconds(3))
        .build());
    assertThat(later.status()).isEqualTo(VersionStatus.APPROVED);
    var input = Map.<String, Object>of("purchaseAmount", 1500, "type", "Gold", "country", "CH");
    assertThat(RuleEngine.evaluate(model, null, input).results()).containsEntry("discount", 15);

    long deadline = System.currentTimeMillis() + 30_000;
    Object discount = 15;
    while (!Integer.valueOf(30).equals(discount) && System.currentTimeMillis() < deadline) {
      sleep(500);
      discount = RuleEngine.evaluate(model, null, input).results().get("discount");
    }
    assertThat(discount).as("active at the effective date, on its own").isEqualTo(30);
    store.delete(model);
  }

  @Test
  void invalidDmn_isRejectedWithReadableMessage() {
    assertThatThrownBy(() -> RuleEngine.register("broken", "<definitions>this is not DMN</definitions>", "me", ""))
        .isInstanceOfSatisfying(RuleEngineApiException.class, ex -> {
          assertThat(ex.code()).isEqualTo(RuleEngineApiException.INVALID_MODEL);
          assertThat(ex.getMessage()).contains("Cannot find the declaration of element 'definitions'");
        });
  }

  /** @return percent, reason and total of the sample invoice */
  private static String discount(BpmClient client, String tier, int laptops) {
    Invoice sample = InvoiceSamples.standard();
    sample.setCustomerTier(tier);
    sample.getLines().get(0).setQuantity(laptops);
    Invoice invoice = TestInvoicePricing.price(client, sample);
    return invoice.getDiscountPercent().stripTrailingZeros().toPlainString() + " " + invoice.getDiscountReason() + " "
        + invoice.getTotal().toPlainString();
  }

  private static int silverDiscount(BpmClient client) {
    return silverDiscount(TestInvoicePricing.price(client, InvoiceSamples.standard()));
  }

  private static int silverDiscount(Invoice invoice) {
    assertThat(invoice.getDiscountReason()).isEqualTo("Silver customer");
    return invoice.getDiscountPercent().intValue();
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    }
  }
}
