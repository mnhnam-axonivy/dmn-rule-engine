package com.axonivy.utils.dmn.rule.engine.mapping;

import static com.axonivy.utils.dmn.rule.engine.mapping.MappedTypes.type;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.lang.reflect.Type;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.axonivy.utils.dmn.rule.engine.test.Customer;
import com.axonivy.utils.dmn.rule.engine.test.Recommendation;
import com.axonivy.utils.dmn.rule.engine.test.Segment;
import com.axonivy.utils.dmn.rule.engine.test.TestData;

import ch.ivyteam.ivy.scripting.objects.CompositeObject;

class TestStructureFit {

  @ParameterizedTest
  @MethodSource("fields")
  void of(MappedType type, Type field, List<String> errors, List<String> warnings) {
    var fit = StructureFit.of(type, field);

    assertThat(fit.errors()).containsExactlyElementsOf(errors);
    assertThat(fit.warnings()).containsExactlyElementsOf(warnings);
    assertThat(fit.fits()).isEqualTo(errors.isEmpty());
  }

  @SuppressWarnings("unused")
  static Stream<Arguments> fields() throws NoSuchMethodException {
    var offer = type("tOffer");
    var notInModel = List.of("the field 'score' of Recommendation is not in the model",
        "the field 'validUntil' of Recommendation is not in the model");
    return Stream.of(
        argumentSet("a date and time fills a Date", offer, Recommendation.class, List.of(), List.of()),
        argumentSet("fields the model lacks", type("tProduct"), Recommendation.class, List.of(), notInModel),
        argumentSet("components the data class lacks or cannot hold", type("tRating"), Recommendation.class,
            List.of("'product' is a String, the model needs a number",
                "the data class Recommendation has no field 'rating'"), notInModel),
        argumentSet("a nested data class", type("tContact"), Customer.class,
            List.of("the data class Address has no field 'address.zip'"),
            List.of("the field 'address.country' of Address is not in the model",
                "the field 'age' of Customer is not in the model",
                "the field 'birthday' of Customer is not in the model",
                "the field 'tags' of Customer is not in the model")),
        argumentSet("an enum is never in a model", type("tMember"), Member.class, List.of(), List.of()),
        argumentSet("a list", type("tAddresses"), TestData.class.getMethod("getPositions").getGenericReturnType(),
            List.of(), List.of("the field 'country' of Address is not in the model")),
        argumentSet("no data class", offer, String.class,
            List.of("the field is a String, the model needs a structure"), List.of()));
  }

  public static class Member extends CompositeObject {

    private static final long serialVersionUID = 1L;

    private String name;
    private Segment segment;

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public Segment getSegment() {
      return segment;
    }

    public void setSegment(Segment segment) {
      this.segment = segment;
    }
  }
}
