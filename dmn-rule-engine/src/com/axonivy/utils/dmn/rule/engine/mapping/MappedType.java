package com.axonivy.utils.dmn.rule.engine.mapping;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The type of an input or a result: a value, a structure, a list, or another type, which is not supported. */
public sealed interface MappedType permits MappedType.Value, MappedType.Structure, MappedType.ListOf, MappedType.Other {

  String STRUCTURE = "structure";
  String LIST_OF = "list of ";
  /** The elements of a list whose type is not declared. */
  String ANY = "Any";

  /** @return e.g. <code>date</code>, <code>structure</code>, <code>list of number</code>; null for no type */
  String label();

  /** @return the type with the types of its components, e.g. <code>structure(tier: string, since: date)</code> */
  default String signature() {
    return signatureOf(this, new HashSet<>());
  }

  /** A structure may contain itself, so each is spelled out once. */
  private static String signatureOf(MappedType type, Set<Structure> visited) {
    return switch (type) {
      case Value value -> value.label();
      case Other other -> other.name() == null ? ANY : other.name();
      case ListOf list -> LIST_OF + signatureOf(list.element(), visited);
      case Structure structure -> {
        if (!visited.add(structure)) {
          yield structure.name() == null ? STRUCTURE : structure.name();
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
      return LIST_OF + (element.label() == null ? ANY : element.label());
    }
  }

  /** E.g. a duration or Any; no type at all if its name is null. */
  record Other(String name) implements MappedType {

    @Override
    public String label() {
      return name;
    }
  }

  /** Its components are added after it is created, so that a component can be the structure itself. */
  final class Structure implements MappedType {

    private final String name;
    private final Map<String, MappedType> components = new LinkedHashMap<>();

    /** @param name of its item definition, e.g. <code>tInvoice</code>; null for a structure inside another */
    public Structure(String name) {
      this.name = name;
    }

    public String name() {
      return name;
    }

    public Map<String, MappedType> components() {
      return Collections.unmodifiableMap(components);
    }

    public void addComponent(String componentName, MappedType type) {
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
