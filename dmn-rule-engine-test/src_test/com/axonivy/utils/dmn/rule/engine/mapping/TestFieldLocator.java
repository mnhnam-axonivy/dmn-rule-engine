package com.axonivy.utils.dmn.rule.engine.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.lang.reflect.Type;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.mapping.FieldLocator.Field;
import com.axonivy.utils.dmn.rule.engine.test.TestData;

class TestFieldLocator {

  @ParameterizedTest
  @CsvSource(textBlock = """
      amount,      in.amount
      age,         in.customer.age
      city,        in.customer.address.city
      Next Step,   in.nextStep
      creditScore,
      """)
  void findByName(String name, String expression) {
    var field = FieldLocator.findByName(TestData.class, "in", name);

    assertThat(field.map(Field::expression)).isEqualTo(Optional.ofNullable(expression));
  }

  @ParameterizedTest
  @MethodSource("expressions")
  void typeOf(String expression, Type type) {
    assertThat(FieldLocator.typeOf(TestData.class, expression)).isEqualTo(Optional.ofNullable(type));
  }

  @Test
  void read_createsNoObjectOnTheWay() {
    var data = new TestData();
    data.setAmount(5);

    assertThat(FieldLocator.read(data, "in.amount")).contains(Optional.of(5));
    assertThat(FieldLocator.read(data, "in.customer.address.city")).contains(Optional.empty());
    assertThat(data.getCustomer()).isNull();
    assertThat(FieldLocator.read(data, "in.unknown")).isEmpty();
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> expressions() {
    return Stream.of(
        argumentSet("a field", "in.amount", Number.class),
        argumentSet("two levels down", "in.customer.address.city", String.class),
        argumentSet("no field", "in.customer.unknown", null));
  }
}
