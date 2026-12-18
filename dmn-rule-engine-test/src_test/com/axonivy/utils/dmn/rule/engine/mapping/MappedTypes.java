package com.axonivy.utils.dmn.rule.engine.mapping;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.kie.dmn.api.core.DMNModel;
import org.kie.dmn.api.core.DMNType;
import org.kie.dmn.api.core.ast.ItemDefNode;
import org.kie.dmn.core.internal.utils.DMNRuntimeBuilder;
import org.kie.internal.io.ResourceFactory;

import com.axonivy.utils.dmn.rule.engine.engine.internal.KieClassLoader;

/** The types KIE compiles from a model. */
public final class MappedTypes {

  private static final String ITEM_DEFINITIONS = """
        <itemDefinition name="tAddress">
          <itemComponent name="city"><typeRef>string</typeRef></itemComponent>
        </itemDefinition>
        <itemDefinition name="tPostalAddress">
          <itemComponent name="city"><typeRef>string</typeRef></itemComponent>
          <itemComponent name="zip"><typeRef>string</typeRef></itemComponent>
        </itemDefinition>
        <itemDefinition name="tAddresses" isCollection="true"><typeRef>tAddress</typeRef></itemDefinition>
        <itemDefinition name="tCities" isCollection="true">
          <itemComponent name="city"><typeRef>string</typeRef></itemComponent>
        </itemDefinition>
        <itemDefinition name="tNames" isCollection="true"><typeRef>string</typeRef></itemDefinition>
        <itemDefinition name="tAnything" isCollection="true"/>
        <itemDefinition name="tAmount"><typeRef>number</typeRef></itemDefinition>
        <itemDefinition name="tCustomer">
          <itemComponent name="name"><typeRef>string</typeRef></itemComponent>
          <itemComponent name="birthday"><typeRef>date</typeRef></itemComponent>
          <itemComponent name="tags" isCollection="true"><typeRef>string</typeRef></itemComponent>
          <itemComponent name="address"><typeRef>tAddress</typeRef></itemComponent>
        </itemDefinition>
        <itemDefinition name="tContact">
          <itemComponent name="name"><typeRef>string</typeRef></itemComponent>
          <itemComponent name="address"><typeRef>tPostalAddress</typeRef></itemComponent>
        </itemDefinition>
        <itemDefinition name="tNode">
          <itemComponent name="name"><typeRef>string</typeRef></itemComponent>
          <itemComponent name="next"><typeRef>tNode</typeRef></itemComponent>
        </itemDefinition>
        <itemDefinition name="tOffer">
          <itemComponent name="product"><typeRef>string</typeRef></itemComponent>
          <itemComponent name="score"><typeRef>number</typeRef></itemComponent>
          <itemComponent name="validUntil"><typeRef>date and time</typeRef></itemComponent>
        </itemDefinition>
        <itemDefinition name="tProduct">
          <itemComponent name="product"><typeRef>string</typeRef></itemComponent>
        </itemDefinition>
        <itemDefinition name="tRating">
          <itemComponent name="product"><typeRef>number</typeRef></itemComponent>
          <itemComponent name="rating"><typeRef>number</typeRef></itemComponent>
        </itemDefinition>
        <itemDefinition name="tMember">
          <itemComponent name="name"><typeRef>string</typeRef></itemComponent>
        </itemDefinition>
      """;

  private static final String INPUT = """
        <inputData id="_input%1$d" name="input%1$d"><variable name="input%1$d" typeRef="%2$s"/></inputData>
      """;

  /** An input that declares a built-in type gets the type itself, not a type of the model. */
  private static final List<String> BUILT_IN_TYPES = List.of("date and time", "days and time duration", "Any");

  private static final DMNModel MODEL = compile();

  private MappedTypes() {}

  public static MappedType value(DmnType type) {
    return new MappedType.Value(type);
  }

  /** @param name of an item definition above or of a built-in type */
  public static MappedType type(String name) {
    return MappedType.of(kieType(name));
  }

  private static DMNType kieType(String name) {
    return MODEL.getItemDefinitions().stream()
        .filter(item -> item.getName().equals(name))
        .map(ItemDefNode::getType)
        .findFirst()
        .orElseGet(() -> MODEL.getInputs().stream()
            .filter(input -> input.getType().getName().equals(name))
            .findFirst().orElseThrow().getType());
  }

  private static DMNModel compile() {
    String inputs = IntStream.range(0, BUILT_IN_TYPES.size())
        .mapToObj(index -> INPUT.formatted(index, BUILT_IN_TYPES.get(index)))
        .collect(Collectors.joining());
    String dmn = """
        <definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
            id="_types" name="types" namespace="https://axonivy.com/dmn/types">
        %s%s</definitions>
        """.formatted(ITEM_DEFINITIONS, inputs);
    var resource = ResourceFactory.newReaderResource(new StringReader(dmn), StandardCharsets.UTF_8.name());
    DMNModel model = KieClassLoader.run(() -> DMNRuntimeBuilder.fromDefaults().buildConfiguration()
        .fromResources(List.of(resource)).getOrElseThrow(IllegalStateException::new).getModels().get(0));
    if (model.hasErrors()) {
      throw new IllegalStateException(model.getMessages().toString());
    }
    return model;
  }
}
