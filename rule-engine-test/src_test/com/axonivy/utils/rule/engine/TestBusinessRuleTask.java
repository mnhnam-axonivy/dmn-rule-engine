package com.axonivy.utils.rule.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.axonivy.utils.rule.engine.RuleEngineConfig.Var;
import com.axonivy.utils.rule.engine.program.internal.RuleErrors;
import com.axonivy.utils.rule.engine.program.internal.RuleTaskExecutor;
import com.axonivy.utils.rule.engine.test.Address;
import com.axonivy.utils.rule.engine.test.Customer;
import com.axonivy.utils.rule.engine.test.Segment;
import com.axonivy.utils.rule.engine.test.TestData;
import com.axonivy.utils.rule.engine.test.mock.MockDmnEngine;
import com.axonivy.utils.rule.engine.test.mock.TestStore;
import com.axonivy.utils.rule.engine.version.VersionStore;
import com.axonivy.utils.rule.engine.version.entity.VersionSource;
import com.axonivy.utils.rule.engine.version.entity.VersionStatus;

import ch.ivyteam.ivy.bpm.engine.client.BpmClient;
import ch.ivyteam.ivy.bpm.engine.client.ExecutionResult;
import ch.ivyteam.ivy.bpm.engine.client.element.BpmProcess;
import ch.ivyteam.ivy.bpm.exec.client.IvyProcessTest;
import ch.ivyteam.ivy.environment.AppFixture;
import ch.ivyteam.ivy.scripting.objects.Date;
import ch.ivyteam.ivy.scripting.objects.DateTime;
import ch.ivyteam.ivy.scripting.objects.Time;

import tools.jackson.databind.JsonNode;

/**
 * The Business Rule Task in a process. The versions are stored in the file area of the test application, the DMN
 * engine is replaced by {@link MockDmnEngine}.
 */
@IvyProcessTest(enableWebServer = true)
class TestBusinessRuleTask {

  private static final BpmProcess RULE_TEST = BpmProcess.name("RuleTest");

  @BeforeEach
  public void setup(AppFixture fixture) {
    MockDmnEngine.reset();
    TestStore.clear();
    fixture.var(Var.AUTO_DEPLOY, "true");
    fixture.var(Var.TIMEOUT_SECONDS, "10");
  }

  /**
   * The element maps the inputs to fields of the process data and of nested data classes, the result to in.discount:
   * a number, two texts and a truth value.
   */
  @Test
  void inputsAndResults_goToTheMappedFields(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:number", "name", "city", "vip:boolean");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":12.5}"));

    var execution = execute(client, "mockDiscount", sampleData());
    TestData result = execution.subResult().param("data", TestData.class);

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getDiscount()).as("result 'discount' is written to in.discount").isEqualTo(12.5);
    assertThat(decidedBy(execution, "mock-discount")).as("the model version is stored on the case").isEqualTo(1);

    var call = MockDmnEngine.calls("evaluate").get(0);
    assertThat(call.dmn()).as("the file of the active version")
        .isEqualTo(VersionStore.current().content("mock-discount", 1));
    JsonNode input = call.input();
    assertThat(input.get("amount").asInt()).as("in.amount").isEqualTo(1500);
    assertThat(input.get("name").asString()).as("in.customer.name").isEqualTo("Jane Doe");
    assertThat(input.get("city").asString()).as("in.customer.address.city").isEqualTo("Zug");
    assertThat(input.get("vip").asBoolean()).as("in.customer.vip").isTrue();
  }

  @Test
  void fieldsThatAreNotSet_areSentAsNull(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:number", "name", "city");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":null}"));
    var data = new TestData();
    data.setDiscount(99);

    TestData result = run(client, "mockDiscount", data);

    assertThat(result.getErrorMessage()).isNull();
    JsonNode input = MockDmnEngine.calls("evaluate").get(0).input();
    assertThat(input.propertyNames()).containsExactlyInAnyOrder("amount", "name", "city");
    assertThat(input.get("amount").isNull()).isTrue();
    assertThat(input.get("name").isNull()).isTrue();
    assertThat(result.getDiscount()).as("a null result clears the field").isNull();
  }

  /** The mapping of the element: an input reads a field or a calculation, the result fills a field of another name. */
  @Test
  void mappedInputsAndResult_useTheChosenProcessData(BpmClient client) {
    // the element maps amount to in.purchaseAmount, name to a calculation and score to in.points
    TestStore.store("mock-explicit", "score:number", "amount:number", "name");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"score\":42}"));
    var data = sampleData();
    data.setPurchaseAmount(2500);

    TestData result = run(client, "mapped", data);

    assertThat(result.getErrorMessage()).isNull();
    JsonNode input = MockDmnEngine.calls("evaluate").get(0).input();
    assertThat(input.get("amount").asInt()).as("chosen: in.purchaseAmount, not in.amount").isEqualTo(2500);
    assertThat(input.get("name").asString()).as("chosen: a calculation").isEqualTo("Jane Doe (GOLD)");
    assertThat(result.getPoints()).as("the result 'score' fills the chosen in.points").isEqualTo(42);
  }

  @Test
  void wholeModel_everyResultGoesToItsField(BpmClient client) {
    TestStore.store("mock-all", "any", "amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results(
        "{\"approved\":true,\"nextStep\":\"Route to CFO\",\"points\":3,\"discount\":10,\"type\":\"Gold\"}"));

    TestData result = run(client, "wholeModel", sampleData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getApproved()).as("truth value").isTrue();
    assertThat(result.getNextStep()).as("text").isEqualTo("Route to CFO");
    assertThat(result.getPoints()).as("number as Integer").isEqualTo(3);
    assertThat(result.getDiscount().intValue()).as("number").isEqualTo(10);
    assertThat(result.getType()).as("no field chosen: not written, though in.type has its name").isEqualTo("Silver");
  }

  /** The element maps the entries of the structure to the fields of a nested data class. */
  @Test
  void structuredResult_fillsTheFieldsOfADataClass(BpmClient client) {
    TestStore.store("mock-recommend", TestStore.dmn("mock-recommend", "offer", List.of("product", "score:number"), "amount:number"),
        VersionSource.API, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"offer\":{\"product\":\"Lamp\",\"score\":0.5}}"));

    TestData result = run(client, "structuredResult", sampleData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getRecommendation().getProduct()).isEqualTo("Lamp");
    assertThat(result.getRecommendation().getScore()).isEqualTo(0.5);
  }

  /**
   * A table with several output columns, one of them named like the decision: each column goes to the field chosen
   * for it. The decision as a whole is no row of the mask, so a column with its name is no whole result.
   */
  @Test
  void columnNamedLikeItsDecision_fillsItsOwnField(BpmClient client) {
    TestStore.store("mock-columns", TestStore.dmn("mock-columns", "discount", List.of("discount:number", "reason"), "amount:number"),
        VersionSource.API, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":{\"discount\":5,\"reason\":\"Gold customer\"}}"));

    TestData result = run(client, "columns", sampleData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getDiscount().intValue()).as("the column discount").isEqualTo(5);
    assertThat(result.getNextStep()).as("the column reason").isEqualTo("Gold customer");
  }

  /**
   * A decision with a type that is not supported is not evaluated: an input that is a duration, also as a component
   * of a structure.
   */
  @Test
  void decisionWithATypeThatIsNotSupported_isNotEvaluated(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:days and time duration");
    String component = TestStore.withTypes(TestStore.dmn("mock-collect", "offices", "amount:tTerms"),
        TestStore.structure("tTerms", "period:days and time duration"));
    TestStore.store("mock-collect", component, VersionSource.API, null);

    TestData duration = run(client, "mockDiscount", sampleData());
    TestData inStructure = run(client, "collected", sampleData());

    assertThat(duration.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(duration.getErrorMessage())
        .contains("The decision 'discount' in model 'mock-discount' uses types that are not supported")
        .contains("the input 'amount' has the type days and time duration")
        .contains("Supported are string, number, boolean, date, time, date and time, structures and lists");
    assertThat(inStructure.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(inStructure.getErrorMessage()).contains("the input 'amount' has the type days and time duration in 'period'");
    assertThat(MockDmnEngine.calls("evaluate")).isEmpty();
  }

  /** The model declares a text, the process data is a number: the Designer marks it in the mask, the element fails. */
  @Test
  void inputOfAnotherTypeThanItsProcessData_raisesMappingError(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:string");

    TestData result = run(client, "mockDiscount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("The input 'amount'")
        .contains("has the type string, but in.amount gives a value of the type Integer");
    assertThat(MockDmnEngine.calls("evaluate")).isEmpty();
  }

  /** A field that is no value, no data class and no list takes no result, here the enum in.upgrade. */
  @Test
  void fieldOfATypeThatIsNotSupported_takesNoResult(BpmClient client) {
    TestStore.store("mock-results", TestStore.dmn("mock-results", "results", List.of("upgrade", "dueDate:date"), "amount:number"),
        VersionSource.API, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"results\":{\"upgrade\":\"GOLD\",\"dueDate\":\"2027-01-31\"}}"));

    TestData result = run(client, "typedResults", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("Cannot write the result to in.upgrade")
        .contains("the field has the type Segment").contains("Supported are String, Boolean, Number");
  }

  /** A result of another type than its field: a text is no list. */
  @Test
  void resultOfAnotherTypeThanItsField_raisesMappingError(BpmClient client) {
    TestStore.store("mock-collect", "offices", "amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"offices\":\"Zug\"}"));

    TestData result = run(client, "collected", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("Cannot write the result to in.positions")
        .contains("The value 'Zug' (String) cannot be converted to");
  }

  /** Each result goes to its field in the type of the field: dates and times, a list, a data class, a list of them. */
  @Test
  void resultsOfEveryType_fillTheirFields(BpmClient client) {
    String dmn = TestStore.withTypes(TestStore.dmn("mock-results", "results", List.of("dueDate:date",
        "deliveredAt:date and time", "openingTime:time", "labels:tLabels", "recommendation:tRecommendation",
        "positions:tAddresses"), "amount:number"),
        TestStore.listOf("tLabels", "string") + TestStore.structure("tRecommendation", "product", "score:number", "validUntil:date")
            + TestStore.structure("tAddress", "city", "country") + TestStore.listOf("tAddresses", "tAddress"));
    TestStore.store("mock-results", dmn, VersionSource.API, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("""
        {"results": {"dueDate": "2027-01-31", "deliveredAt": "2027-01-15T16:45:00", "openingTime": "07:30:00",
          "labels": ["express", "fragile"], "recommendation": {"product": "Lamp", "score": 0.5, "validUntil": "2027-02-28"},
          "positions": [{"city": "Basel", "country": "CH"}]}}"""));

    TestData result = run(client, "typedResults", sampleData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getDueDate()).isEqualTo(new Date(2027, 1, 31));
    assertThat(result.getDeliveredAt()).isEqualTo(new DateTime(2027, 1, 15, 16, 45, 0));
    assertThat(result.getOpeningTime()).isEqualTo(new Time(7, 30, 0));
    assertThat(result.getLabels()).containsExactly("express", "fragile");
    assertThat(result.getRecommendation().getProduct()).isEqualTo("Lamp");
    assertThat(result.getRecommendation().getValidUntil()).isEqualTo(new Date(2027, 2, 28));
    assertThat(result.getPositions()).singleElement().extracting(Address::getCity).isEqualTo("Basel");
  }

  /** A table that gives every matching rule, here with the hit policy COLLECT, gives its rows: a list of data classes. */
  @Test
  void rowsOfEveryMatchingRule_fillAListOfDataClasses(BpmClient client) {
    String table = TestStore.dmn("mock-collect", "offices", List.of("city", "country"), "amount:number");
    TestStore.store("mock-collect", TestStore.withHitPolicy(table, "COLLECT"), VersionSource.API, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results(
        "{\"offices\":[{\"city\":\"Zug\",\"country\":\"CH\"},{\"city\":\"Vienna\",\"country\":\"AT\"}]}"));

    TestData result = run(client, "collected", sampleData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getPositions()).extracting(Address::getCity).containsExactly("Zug", "Vienna");
  }

  /**
   * The model says one row, the DMN engine gives a list: the fields of the columns are not filled with nothing, the
   * element fails.
   */
  @Test
  void resultThatIsNotOneRow_raisesMappingError(BpmClient client) {
    TestStore.store("mock-columns", TestStore.dmn("mock-columns", "discount", List.of("discount:number", "reason"), "amount:number"),
        VersionSource.API, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results(
        "{\"discount\":[{\"discount\":5,\"reason\":\"a\"},{\"discount\":7,\"reason\":\"b\"}]}"));
    TestData data = sampleData();
    data.setDiscount(99);

    TestData result = run(client, "columns", data);

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("The decision 'discount' has the output columns [discount, reason]")
        .contains("not one row");
    assertThat(result.getDiscount().intValue()).as("the field keeps its value").isEqualTo(99);
  }

  /** An element saved before its mask had a mapping maps nothing: it finds the fields by name, as it did then. */
  @Test
  void elementWithoutAnyMapping_findsTheFieldsByName(BpmClient client) {
    TestStore.store("mock-legacy", "discount:number", "amount:number", "vip:boolean", "city");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":12.5}"));

    TestData result = run(client, "legacy", sampleData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getDiscount()).as("the result discount in in.discount").isEqualTo(12.5);
    JsonNode input = MockDmnEngine.calls("evaluate").get(0).input();
    assertThat(input.get("city").asString()).as("in.customer.address.city").isEqualTo("Zug");
  }

  @Test
  void decimalAndWholeNumbers_areSentAsJson(BpmClient client) {
    TestStore.store("mock-types", "check:boolean", "amount:number", "quantity:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"check\":true}"));
    var data = sampleData();
    data.setAmount(99.95);
    data.setQuantity(3);

    TestData result = run(client, "types", data);

    assertThat(result.getErrorMessage()).isNull();
    JsonNode input = MockDmnEngine.calls("evaluate").get(0).input();
    assertThat(input.get("amount").asDouble()).as("the Number field in.amount").isEqualTo(99.95);
    assertThat(input.get("quantity").asInt()).as("the Integer field in.quantity").isEqualTo(3);
  }

  /** Process data of another type than its input is not mapped: the message names the input and both types. */
  @Test
  void processDataOfAnotherType_raisesMappingError(BpmClient client) {
    TestStore.store("mock-types", "check:boolean", "amount:number", "customer");

    TestData result = run(client, "types", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("The input 'customer'")
        .contains("has the type string, but in.customer gives a value of the type Customer");
    assertThat(MockDmnEngine.calls("evaluate")).as("nothing is sent").isEmpty();
  }

  /** A field of a data class of another type than the component of its structure: the message says which one. */
  @Test
  void componentOfAnotherType_raisesMappingErrorThatSaysWhere(BpmClient client) {
    TestStore.store("mock-types", TestStore.withTypes(TestStore.dmn("mock-types", "check:boolean", "customer:tCustomer"),
        TestStore.structure("tCustomer", "name:number")), VersionSource.API, null);

    TestData result = run(client, "types", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("The component 'name' of the input 'customer'")
        .contains("has the type number, but in.customer.name gives a value of the type String");
    assertThat(MockDmnEngine.calls("evaluate")).isEmpty();
  }

  /** The structure of the model has a component that the data class lacks. */
  @Test
  void dataClassWithoutAComponentOfItsStructure_raisesMappingError(BpmClient client) {
    TestStore.store("mock-types", TestStore.withTypes(TestStore.dmn("mock-types", "check:boolean", "customer:tCustomer"),
        TestStore.structure("tCustomer", "name", "nickname")), VersionSource.API, null);

    TestData result = run(client, "types", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("Cannot map in.customer to the input 'customer'")
        .contains("the data class Customer has no field 'nickname'");
  }

  /** Dates and times go to the DMN engine as ISO texts, in the time zone of the engine; a list of data classes as a list. */
  @Test
  void datesTimesAndLists_areSentAsIsoTextsAndLists(BpmClient client) {
    String dmn = TestStore.withTypes(TestStore.dmn("mock-types", "check:boolean", "orderDate:date",
        "orderedAt:date and time", "openingTime:time", "positions:tAddresses"),
        TestStore.structure("tAddress", "city") + TestStore.listOf("tAddresses", "tAddress"));
    TestStore.store("mock-types", dmn, VersionSource.API, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"check\":true}"));

    TestData result = run(client, "types", typedData());

    assertThat(result.getErrorMessage()).isNull();
    JsonNode input = MockDmnEngine.calls("evaluate").get(0).input();
    assertThat(input.get("orderDate").asString()).isEqualTo("2026-12-15");
    assertThat(input.get("orderedAt").asString()).isEqualTo("2026-12-15T09:30:00");
    assertThat(input.get("openingTime").asString()).isEqualTo("08:00:00");
    assertThat(input.get("positions").size()).isEqualTo(2);
    assertThat(input.get("positions").get(1).get("city").asString()).isEqualTo("Bern");
    assertThat(input.get("positions").get(1).has("country")).as("only the components of the structure").isFalse();
  }

  /**
   * The file New DMN Rule of the VS Code extension writes from the data classes TestData and Recommendation: the
   * process data is its one input, a structure, and its result fills the fields of in.recommendation.
   */
  @Test
  void dataClass_isSentAsTheStructureOfItsInput(BpmClient client) {
    TestStore.store("generated-rule", TestStore.generatedRule(), VersionSource.API, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results(
        "{\"generated_rule\":{\"product\":\"Gold offer\",\"score\":2.5,\"validUntil\":\"2027-01-31\"}}"));

    TestData result = run(client, "generatedRule", typedData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getRecommendation().getProduct()).isEqualTo("Gold offer");
    assertThat(result.getRecommendation().getScore()).isEqualTo(2.5);
    assertThat(result.getRecommendation().getValidUntil()).isEqualTo(new Date(2027, 1, 31));

    JsonNode testData = MockDmnEngine.calls("evaluate").get(0).input().get("testData");
    assertThat(testData.get("amount").asInt()).isEqualTo(1500);
    assertThat(testData.get("orderDate").asString()).isEqualTo("2026-12-15");
    assertThat(testData.get("orderedAt").asString()).isEqualTo("2026-12-15T09:30:00");
    assertThat(testData.get("openingTime").asString()).isEqualTo("08:00:00");
    assertThat(testData.get("positions").get(1).get("country").asString()).isEqualTo("CH");
    assertThat(testData.get("labels").get(0).asString()).isEqualTo("new");
    assertThat(testData.get("recommendation").isNull()).as("a data class that is not set").isTrue();
    assertThat(testData.has("deliveryTime")).as("a Duration is no component: New DMN Rule leaves it out").isFalse();
    JsonNode customer = testData.get("customer");
    assertThat(customer.get("birthday").asString()).isEqualTo("1985-03-07");
    assertThat(customer.get("lastContact").asString()).isEqualTo("2026-11-14T08:15:30");
    assertThat(customer.get("tags").get(1).asString()).isEqualTo("newsletter");
    assertThat(customer.get("address").get("city").asString()).isEqualTo("Zug");
    assertThat(customer.has("segment")).as("nor an enum").isFalse();
  }

  @Test
  void dmnError_raisesBpmnError(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.failed("discount", "the value is not allowed"));

    TestData result = run(client, "mockDiscount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.DMN);
    assertThat(result.getErrorMessage()).contains("the value is not allowed");
    assertThat(result.getDiscount()).isNull();
  }

  @Test
  void unknownModel_raisesBpmnError(BpmClient client) {
    TestData result = run(client, "mockDiscount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.DMN);
    assertThat(result.getErrorMessage()).contains("mock-discount");
    assertThat(MockDmnEngine.calls()).as("nothing to evaluate").isEmpty();
  }

  @Test
  void timeout_raisesBpmnError(BpmClient client, AppFixture fixture) {
    fixture.var(Var.TIMEOUT_SECONDS, "1");
    TestStore.store("mock-slow", "slow:number");
    MockDmnEngine.onEvaluate(call -> {
      sleep(4000);
      return MockDmnEngine.results("{\"slow\":1}");
    });

    long start = System.currentTimeMillis();
    TestData result = run(client, "timeout", sampleData());
    long duration = System.currentTimeMillis() - start;

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.TIMEOUT);
    assertThat(duration).as("RuleEngine.TimeoutSeconds is 1 second").isLessThan(3500);
  }

  /** The element maps no process data to the input type: the field in.type is not taken for its name. */
  @Test
  void inputWithoutMapping_raisesMappingError(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:number", "type");

    TestData result = run(client, "mockDiscount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("[type]")
        .contains("Choose the process data of each input in the section Input of the Business Rule Task");
    assertThat(MockDmnEngine.calls("evaluate")).isEmpty();
  }

  @Test
  void resultThatDoesNotFitTheField_raisesMappingError(BpmClient client) {
    TestStore.store("mock-discount", "discount:number", "amount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":\"a lot\"}"));

    TestData result = run(client, "mockDiscount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("in.discount").contains("a lot");
  }

  @Test
  void elementWithoutDecision_raisesMappingError(BpmClient client) {
    TestData result = run(client, "unconfigured", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.MAPPING);
    assertThat(result.getErrorMessage()).contains("No decision selected");
  }

  @Test
  void dmnFileOfTheProject_isStoredAsVersion_once(BpmClient client) {
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":15}"));
    var data = sampleData();
    data.setType("Gold");

    TestData first = run(client, "demoDiscount", data);
    TestData second = run(client, "demoDiscount", data);

    assertThat(first.getErrorMessage()).isNull();
    assertThat(first.getDiscount().intValue()).isEqualTo(15);
    assertThat(second.getDiscount().intValue()).isEqualTo(15);
    var versions = VersionStore.current().versions("discount");
    assertThat(versions).as("unchanged content is stored once").hasSize(1);
    assertThat(versions.get(0).source()).isEqualTo(VersionSource.PROJECT);
    assertThat(versions.get(0).author()).as("the application and its version").matches(".+ v\\d+");
    assertThat(versions.get(0).description()).startsWith("Deployed with project rule-engine-test");
    assertThat(versions.get(0).status()).as("the first version goes live").isEqualTo(VersionStatus.ACTIVE);
    assertThat(MockDmnEngine.calls("validate")).as("the DMN engine checks the file before it is stored").hasSize(1);
    var evaluations = MockDmnEngine.calls("evaluate");
    assertThat(evaluations).as("every evaluation sends the file").hasSize(2);
    assertThat(evaluations.get(0).dmn()).isEqualTo(VersionStore.current().content("discount", 1));
    JsonNode input = evaluations.get(0).input();
    assertThat(input.propertyNames()).as("the inputs of dmn/discount.dmn")
        .containsExactlyInAnyOrder("purchaseAmount", "type", "country");
    assertThat(input.get("type").asString()).isEqualTo("Gold");
  }

  @Test
  void dmnFileWithErrors_isNotStored(BpmClient client) {
    MockDmnEngine.onValidate(call -> MockDmnEngine.findings("no such column"));

    TestData result = run(client, "demoDiscount", sampleData());

    assertThat(result.getErrorCode()).isEqualTo(RuleErrors.DMN);
    assertThat(result.getErrorMessage()).contains("no such column");
    assertThat(VersionStore.current().exists("discount")).isFalse();
  }

  /**
   * A rule owner added a column in the Portal: the file does not know it, the version that answers needs it. The
   * element maps it already.
   */
  @Test
  void versionFromThePortal_answers_withTheInputsItNeeds(BpmClient client) {
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":20}"));
    run(client, "demoDiscount", sampleData()); // stores the file as version 1
    TestStore.store("discount", TestStore.dmn("discount", "discount:number", "purchaseAmount:number", "type", "country", "city"),
        VersionSource.PORTAL, true);

    var execution = execute(client, "demoDiscount", sampleData());
    TestData result = execution.subResult().param("data", TestData.class);

    assertThat(result.getErrorMessage()).isNull();
    assertThat(result.getDiscount().intValue()).isEqualTo(20);
    assertThat(decidedBy(execution, "discount")).isEqualTo(2);
    var evaluation = MockDmnEngine.calls("evaluate").get(1);
    assertThat(evaluation.dmn()).isEqualTo(VersionStore.current().content("discount", 2));
    assertThat(evaluation.input().propertyNames()).as("the inputs of the version from the Portal")
        .containsExactlyInAnyOrder("purchaseAmount", "type", "country", "city");
    assertThat(evaluation.input().get("city").asString()).as("mapped to in.customer.address.city").isEqualTo("Zug");
    assertThat(VersionStore.current().versions("discount")).as("the unchanged file is not stored again").hasSize(2);
  }

  /** A version from the project is replaced by the file: the file says what is needed. */
  @Test
  void versionFromTheProject_isReplacedByTheFile(BpmClient client) {
    TestStore.store("discount", TestStore.dmn("discount", "discount:number", "purchaseAmount:number", "type", "country", "segment"),
        VersionSource.PROJECT, null);
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":15}"));

    run(client, "demoDiscount", sampleData());

    var evaluation = MockDmnEngine.calls("evaluate").get(0);
    assertThat(evaluation.dmn()).as("the file, stored as version 2")
        .isEqualTo(VersionStore.current().content("discount", 2));
    assertThat(evaluation.input().propertyNames()).containsExactlyInAnyOrder("purchaseAmount", "type", "country");
    assertThat(VersionStore.current().version("discount", 1).status()).isEqualTo(VersionStatus.RETIRED);
  }

  @Test
  void autoDeployOff_evaluatesTheStoredVersion(BpmClient client, AppFixture fixture) {
    fixture.var(Var.AUTO_DEPLOY, "false");
    TestStore.store("discount", "discount:number", "purchaseAmount:number");
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":15}"));

    TestData result = run(client, "demoDiscount", sampleData());

    assertThat(result.getErrorMessage()).isNull();
    assertThat(MockDmnEngine.calls("validate")).as("the file of the project is not stored").isEmpty();
    assertThat(MockDmnEngine.calls("evaluate").get(0).input().propertyNames()).containsExactly("purchaseAmount");
  }

  static TestData run(BpmClient client, String signature, TestData data) {
    return execute(client, signature, data).subResult().param("data", TestData.class);
  }

  static ExecutionResult execute(BpmClient client, String signature, TestData data) {
    return client.start()
        .subProcess(RULE_TEST.elementName(signature + "(TestData)"))
        .withParam("data", data)
        .execute();
  }

  /** @return the version that decided, as the Business Rule Task stores it on the case */
  static Integer decidedBy(ExecutionResult execution, String model) {
    String version = execution.workflow().activeCase().customFields()
        .stringField(RuleTaskExecutor.VERSION_FIELD_PREFIX + model).getOrNull();
    return version == null ? null : Integer.valueOf(version);
  }

  static TestData sampleData() {
    var address = new Address();
    address.setCity("Zug");
    address.setCountry("CH");
    var customer = new Customer();
    customer.setName("Jane Doe");
    customer.setSegment(Segment.GOLD);
    customer.setAge(41);
    customer.setVip(true);
    customer.setBirthday(new Date(1985, 3, 7));
    customer.setLastContact(new DateTime(2026, 11, 14, 8, 15, 30));
    customer.setTags(ch.ivyteam.ivy.scripting.objects.List.create(String.class, List.of("vip", "newsletter")));
    customer.setAddress(address);
    var data = new TestData();
    data.setCustomer(customer);
    data.setAmount(1500);
    data.setPurchaseAmount(1500);
    data.setType("Silver");
    return data;
  }

  /** The sample data with a date, a date and time, a time, a list of texts and a list of data classes. */
  static TestData typedData() {
    var data = sampleData();
    data.setOrderDate(new Date(2026, 12, 15));
    data.setOrderedAt(new DateTime(2026, 12, 15, 9, 30, 0));
    data.setOpeningTime(new Time(8, 0, 0));
    data.setLabels(ch.ivyteam.ivy.scripting.objects.List.create(String.class, List.of("new")));
    data.setPositions(ch.ivyteam.ivy.scripting.objects.List.create(Address.class, List.of(address("Zug"), address("Bern"))));
    return data;
  }

  private static Address address(String city) {
    var address = new Address();
    address.setCity(city);
    address.setCountry("CH");
    return address;
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    }
  }
}
