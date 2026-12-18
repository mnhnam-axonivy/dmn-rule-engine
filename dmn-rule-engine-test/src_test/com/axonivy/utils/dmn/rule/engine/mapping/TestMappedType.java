package com.axonivy.utils.dmn.rule.engine.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.mapping.MappedType.Any;
import com.axonivy.utils.dmn.rule.engine.mapping.MappedType.ListOf;
import com.axonivy.utils.dmn.rule.engine.mapping.MappedType.Structure;
import com.axonivy.utils.dmn.rule.engine.mapping.MappedType.Unsupported;
import com.axonivy.utils.dmn.rule.engine.mapping.MappedType.Value;

class TestMappedType {

  @ParameterizedTest
  @MethodSource("types")
  void of(String name, Class<? extends MappedType> kind, String label, String signature) {
    var type = MappedTypes.type(name);

    assertThat(type).isInstanceOf(kind);
    assertThat(type.label()).isEqualTo(label);
    assertThat(type.signature()).isEqualTo(signature);
  }

  @Test
  void structureThatContainsItself_isSpelledOutOnce() {
    assertThat(MappedTypes.type("tNode").signature()).isEqualTo("structure(name: string, next: tNode)");
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> types() {
    return Stream.of(
        argumentSet("a value", "date and time", Value.class, "date and time", "date and time"),
        argumentSet("a type of the model on a built-in type", "tAmount", Value.class, "number", "number"),
        argumentSet("a type that is not supported", "days and time duration", Unsupported.class,
            "days and time duration", "days and time duration"),
        argumentSet("no type", "Any", Any.class, "Any", "Any"),
        argumentSet("a structure", "tAddress", Structure.class, "structure", "structure(city: string)"),
        argumentSet("a list", "tAddresses", ListOf.class, "list of structure", "list of structure(city: string)"),
        argumentSet("a list that spells out its structure", "tCities", ListOf.class, "list of structure",
            "list of structure(city: string)"),
        argumentSet("a list of values", "tNames", ListOf.class, "list of string", "list of string"),
        argumentSet("a list without a type", "tAnything", ListOf.class, "list of Any", "list of Any"));
  }
}
