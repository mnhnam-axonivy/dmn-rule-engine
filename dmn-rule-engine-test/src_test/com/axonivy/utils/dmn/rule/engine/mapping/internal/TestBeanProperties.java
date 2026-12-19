package com.axonivy.utils.dmn.rule.engine.mapping.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.mapping.internal.BeanProperties.Property;
import com.axonivy.utils.dmn.rule.engine.test.Customer;

class TestBeanProperties {

  @ParameterizedTest
  @MethodSource("beans")
  void of_fieldsInDeclarationOrder_thenGettersWithoutAField(Class<?> type, List<String> names) {
    assertThat(BeanProperties.of(type)).extracting(Property::name).containsExactlyElementsOf(names);
  }

  @Test
  void property_readsAndWritesTheField() {
    var customer = new Customer();
    var name = BeanProperties.find(Customer.class, "name").orElseThrow();

    name.write(customer, "Jane Doe");

    assertThat(name.read(customer)).isEqualTo("Jane Doe");
    assertThat(BeanProperties.find(Customer.class, "unknown")).isEmpty();
  }

  @Test
  void propertyWithoutSetter_cannotBeWritten() {
    var size = BeanProperties.find(Box.class, "size").orElseThrow();

    assertThatThrownBy(() -> size.write(new Box(), 2)).isInstanceOf(IllegalArgumentException.class)
        .hasMessage("the field 'size' of Box has no setter");
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> beans() {
    return Stream.of(
        argumentSet("a data class", Customer.class, List.of("name", "age", "birthday", "tags", "address")),
        argumentSet("a getter without a field", Box.class, List.of("label", "size")));
  }

  public static class Box {

    private String label;

    public String getLabel() {
      return label;
    }

    public void setLabel(String label) {
      this.label = label;
    }

    public int getSize() {
      return 1;
    }
  }
}
