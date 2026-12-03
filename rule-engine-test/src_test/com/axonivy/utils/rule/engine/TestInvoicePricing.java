package com.axonivy.utils.rule.engine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.axonivy.utils.rule.engine.demo.Invoice;
import com.axonivy.utils.rule.engine.demo.InvoiceSamples;
import com.axonivy.utils.rule.engine.program.internal.RuleErrors;
import com.axonivy.utils.rule.engine.test.mock.MockDmnEngine;
import com.axonivy.utils.rule.engine.test.mock.TestStore;

import ch.ivyteam.ivy.bpm.engine.client.BpmClient;
import ch.ivyteam.ivy.bpm.engine.client.ExecutionResult;
import ch.ivyteam.ivy.bpm.engine.client.element.BpmElement;
import ch.ivyteam.ivy.bpm.engine.client.element.BpmProcess;
import ch.ivyteam.ivy.bpm.exec.client.IvyProcessTest;

/** The callable InvoicePricing of the demo, with {@link MockDmnEngine} answering for the sample invoice. */
@IvyProcessTest(enableWebServer = true)
class TestInvoicePricing {

  static final BpmElement PRICE = BpmProcess.name("InvoicePricing").elementName("price(Invoice)");

  @BeforeEach
  public void setup() {
    MockDmnEngine.reset();
    TestStore.clear();
  }

  @Test
  void discountIsRoundedToTheCent(BpmClient client) {
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.results("{\"discount\":{\"discountPercent\":2.5,\"discountReason\":\"Odd\"}}"));
    Invoice sample = InvoiceSamples.standard();
    sample.getLines().get(0).setQuantity(1);
    sample.getLines().get(0).setUnitPrice(new java.math.BigDecimal("0.30"));

    Invoice invoice = price(client, sample);

    assertThat(invoice.getOrderAmount()).isEqualByComparingTo("4400.30");
    assertThat(invoice.getDiscountAmount()).as("110.0075, half up").isEqualByComparingTo("110.01");
    assertThat(invoice.getTotal()).isEqualByComparingTo("4290.29");
  }

  @Test
  void ruleEngineError_isAnswered_notThrown(BpmClient client) {
    MockDmnEngine.onEvaluate(call -> MockDmnEngine.failed("discount", "no rule matched"));

    var result = execute(client, InvoiceSamples.standard()).subResult();

    assertThat(result.param("errorCode", String.class)).isEqualTo(RuleErrors.DMN);
    assertThat(result.param("errorMessage", String.class)).contains("no rule matched");
    assertThat(result.param("invoice", Invoice.class).getTotal()).isNull();
  }

  static Invoice price(BpmClient client, Invoice invoice) {
    return execute(client, invoice).subResult().param("invoice", Invoice.class);
  }

  static ExecutionResult execute(BpmClient client, Invoice invoice) {
    return client.start().subProcess(PRICE).withParam("invoice", invoice).execute();
  }
}
