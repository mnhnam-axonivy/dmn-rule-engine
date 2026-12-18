package com.axonivy.utils.dmn.rule.engine.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.mapping.MappedType.ListOf;
import com.axonivy.utils.dmn.rule.engine.mapping.MappedType.Other;
import com.axonivy.utils.dmn.rule.engine.mapping.MappedType.Structure;
import com.axonivy.utils.dmn.rule.engine.mapping.MappedType.Value;

class TestMappedType {

  @ParameterizedTest
  @MethodSource("types")
  void labelAndSignature(MappedType type, String label, String signature) {
    assertThat(type.label()).isEqualTo(label);
    assertThat(type.signature()).isEqualTo(signature);
  }

  @Test
  void structureThatContainsItself_isSpelledOutOnce() {
    var node = new Structure("tNode");
    node.addComponent("name", new Value(DmnType.STRING));
    node.addComponent("next", node);

    assertThat(node.signature()).isEqualTo("structure(name: string, next: tNode)");
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> types() {
    var address = new Structure("tAddress");
    address.addComponent("city", new Value(DmnType.STRING));
    return Stream.of(
        argumentSet("a value", new Value(DmnType.DATE_AND_TIME), "date and time", "date and time"),
        argumentSet("a structure", address, "structure", "structure(city: string)"),
        argumentSet("a list", new ListOf(address), "list of structure", "list of structure(city: string)"),
        argumentSet("another type", new Other("days and time duration"), "days and time duration",
            "days and time duration"),
        argumentSet("no type", new Other(null), null, "Any"),
        argumentSet("a list without a type", new ListOf(new Other(null)), "list of Any", "list of Any"));
  }
}
