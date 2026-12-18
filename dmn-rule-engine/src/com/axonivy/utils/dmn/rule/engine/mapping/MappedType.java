package com.axonivy.utils.dmn.rule.engine.mapping;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.kie.dmn.api.core.DMNType;
import org.kie.dmn.typesafe.DMNTypeUtils;

/** The type of an input or a result: a value, a structure, a list, Any, or a type that is not supported. */
public sealed interface MappedType
    permits MappedType.Value, MappedType.Structure, MappedType.ListOf, MappedType.Any, MappedType.Unsupported {

  String STRUCTURE = "structure";
  String LIST_OF = "list of ";
  String ANY = "Any";

  /** @return e.g. <code>date</code>, <code>structure</code>, <code>list of number</code> */
  String label();

  /** @return the type with the types of its components, e.g. <code>structure(tier: string, since: date)</code> */
  default String signature() {
    return signatureOf(this, new HashSet<>());
  }

  /** @param type as KIE compiled it from the model */
  static MappedType of(DMNType type) {
    return of(type, new IdentityHashMap<>());
  }

  private static MappedType of(DMNType type, Map<DMNType, Structure> structures) {
    // KIE marks Any as a collection
    if (DMNTypeUtils.isFEELAny(type)) {
      return new Any();
    }
    if (type.isCollection()) {
      // a list whose item definition spells out the components has no base type: they are its own
      var element = type.getBaseType() == null ? structure(type, structures) : of(type.getBaseType(), structures);
      return new ListOf(element);
    }
    if (type.isComposite()) {
      return structure(type, structures);
    }
    // a type of the model on a built-in type, e.g. tAmount on number
    if (!DMNTypeUtils.isFEELBuiltInType(type) && type.getBaseType() != null) {
      return of(type.getBaseType(), structures);
    }
    return DmnType.ofDmn(type.getName()).<MappedType>map(Value::new).orElseGet(() -> new Unsupported(type.getName()));
  }

  private static Structure structure(DMNType type, Map<DMNType, Structure> structures) {
    var known = structures.get(type);
    if (known != null) {
      return known;
    }
    var structure = new Structure(type.getName());
    structures.put(type, structure);
    type.getFields().forEach((name, component) -> structure.addComponent(name, of(component, structures)));
    return structure;
  }

  /** A structure may contain itself, so each is spelled out once. */
  private static String signatureOf(MappedType type, Set<Structure> visited) {
    return switch (type) {
      case Value _, Any _, Unsupported _ -> type.label();
      case ListOf list -> LIST_OF + signatureOf(list.element(), visited);
      case Structure structure -> {
        if (!visited.add(structure)) {
          yield structure.name();
        }
        yield structure.components().entrySet().stream()
            .map(component -> component.getKey() + ": " + signatureOf(component.getValue(), visited))
            .collect(Collectors.joining(", ", STRUCTURE + "(", ")"));
      }
    };
  }

  record Value(DmnType type) implements MappedType {

    @Override
    public String label() {
      return type.dmnName();
    }
  }

  record ListOf(MappedType element) implements MappedType {

    @Override
    public String label() {
      return LIST_OF + element.label();
    }
  }

  /** No type declared. */
  record Any() implements MappedType {

    @Override
    public String label() {
      return ANY;
    }
  }

  /** @param name e.g. <code>days and time duration</code> */
  record Unsupported(String name) implements MappedType {

    @Override
    public String label() {
      return name;
    }
  }

  /** Its components are added after it is created, so that a component can be the structure itself. */
  final class Structure implements MappedType {

    private final String name;
    private final Map<String, MappedType> components = new LinkedHashMap<>();

    /** @param name of its item definition, e.g. <code>tInvoice</code>, or of its component */
    Structure(String name) {
      this.name = name;
    }

    public String name() {
      return name;
    }

    public Map<String, MappedType> components() {
      return Collections.unmodifiableMap(components);
    }

    void addComponent(String componentName, MappedType type) {
      components.put(componentName, type);
    }

    @Override
    public String label() {
      return STRUCTURE;
    }

    @Override
    public String toString() {
      return signature();
    }
  }
}
