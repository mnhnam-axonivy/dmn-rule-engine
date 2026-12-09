import { XMLParser } from 'fast-xml-parser';
import type { FeelType } from '../dmn/dmn-generator';

/** A type of a model, as the connector maps it, see MappedType of rule-engine. */
export type DmnType =
  | { kind: 'value'; name: FeelType }
  | { kind: 'structure'; name?: string; components: { name: string; type: DmnType }[] }
  | { kind: 'list'; element: DmnType }
  | { kind: 'other'; name?: string };

export type DmnVariable = { name: string; type: DmnType };
/** @param requiredInputs every input it needs, also through other decisions */
export type DmnDecision = { name: string; requiredInputs: string[]; outputs: DmnVariable[] };
export type DmnModel = { inputs: DmnVariable[]; decisions: DmnDecision[] };

type XmlNode = Record<string, unknown>;

const ARRAYS = new Set(['itemDefinition', 'itemComponent', 'inputData', 'decision', 'informationRequirement', 'output']);
const FEEL_TYPES: Record<string, FeelType> = {
  string: 'string',
  number: 'number',
  boolean: 'boolean',
  date: 'date',
  time: 'time',
  'date and time': 'date and time',
  // DMN 1.1
  dateTime: 'date and time'
};
/** The hit policies of a table that give every matching rule: a list. */
const LIST_POLICIES = new Set(['COLLECT', 'RULE ORDER', 'OUTPUT ORDER']);

const parser = new XMLParser({
  ignoreAttributes: false,
  attributeNamePrefix: '',
  removeNSPrefix: true,
  parseTagValue: false,
  parseAttributeValue: false,
  isArray: name => ARRAYS.has(name)
});

const nodes = (value: unknown): XmlNode[] => (Array.isArray(value) ? value : value ? [value] : []) as XmlNode[];
const text = (value: unknown): string | undefined => {
  if (typeof value === 'string') {
    return value.trim() || undefined;
  }
  const node = value as XmlNode | undefined;
  return typeof node?.['#text'] === 'string' ? node['#text'].trim() || undefined : undefined;
};
const attribute = (node: XmlNode | undefined, name: string) => (typeof node?.[name] === 'string' ? (node[name] as string) : undefined);
const idOf = (href?: string) => href?.slice(href.indexOf('#') + 1);

export const typeLabel = (type: DmnType, visited = new Set<DmnType>()): string => {
  switch (type.kind) {
    case 'value':
      return type.name;
    case 'structure':
      return 'structure';
    case 'list':
      if (visited.has(type)) {
        return 'list';
      }
      visited.add(type);
      return `list of ${typeLabel(type.element, visited)}`;
    default:
      return type.name ?? 'Any';
  }
};

/** Item definitions resolved to what they stand for; each read once, as a structure may contain itself. */
class TypeReader {
  private readonly read = new Map<string, DmnType>();

  constructor(private readonly items: Map<string, XmlNode>) {}

  of(typeRef?: string): DmnType {
    if (!typeRef) {
      return { kind: 'other' };
    }
    let name = typeRef.trim();
    const prefixEnd = name.indexOf(':');
    if (prefixEnd > 0 && !this.items.has(name)) {
      name = name.slice(prefixEnd + 1);
    }
    const item = this.items.get(name);
    if (!item) {
      const feel = FEEL_TYPES[name];
      return feel ? { kind: 'value', name: feel } : { kind: 'other', name };
    }
    return this.read.get(name) ?? this.definition(item, name);
  }

  private definition(item: XmlNode, name?: string): DmnType {
    const collection = attribute(item, 'isCollection') === 'true';
    const components = nodes(item.itemComponent);
    if (components.length > 0) {
      const structure: DmnType & { kind: 'structure' } = { kind: 'structure', name, components: [] };
      const type: DmnType = collection ? { kind: 'list', element: structure } : structure;
      this.remember(name, type);
      components.forEach(component =>
        structure.components.push({ name: attribute(component, 'name') ?? '', type: this.definition(component) })
      );
      return type;
    }
    this.remember(name, { kind: 'other', name });
    const base = text(item.typeRef) ? this.of(text(item.typeRef)) : ({ kind: 'other', name } as DmnType);
    const type: DmnType = collection ? { kind: 'list', element: base } : base;
    this.remember(name, type);
    return type;
  }

  private remember(name: string | undefined, type: DmnType) {
    if (name) {
      this.read.set(name, type);
    }
  }
}

/** A table with several output columns gives a row; a column without a type has the type of its decision's component. */
const outputs = (decision: XmlNode, types: TypeReader): DmnVariable[] => {
  const name = attribute(decision, 'name') ?? '';
  let typeRef = attribute(decision.variable as XmlNode, 'typeRef');
  const table = decision.decisionTable as XmlNode | undefined;
  if (table) {
    const columns = nodes(table.output);
    const everyRule = LIST_POLICIES.has(attribute(table, 'hitPolicy') ?? '') && attribute(table, 'aggregation') === undefined;
    if (columns.length > 1) {
      const decisionType = types.of(typeRef);
      const row: DmnType & { kind: 'structure' } = {
        kind: 'structure',
        components: columns.map(column => {
          const columnName = attribute(column, 'name') ?? attribute(column, 'label') ?? '';
          const columnType = attribute(column, 'typeRef');
          const fromDecision =
            decisionType.kind === 'structure' ? decisionType.components.find(component => component.name === columnName)?.type : undefined;
          return { name: columnName, type: columnType ? types.of(columnType) : (fromDecision ?? { kind: 'other' }) };
        })
      };
      return everyRule ? [{ name, type: { kind: 'list', element: row } }] : row.components.map(component => ({ ...component }));
    }
    if (!typeRef && columns.length === 1) {
      typeRef = attribute(columns[0], 'typeRef');
    }
    if (everyRule) {
      return [{ name, type: { kind: 'list', element: types.of(typeRef) } }];
    }
  }
  return [{ name, type: types.of(typeRef) }];
};

/** What a .dmn file offers: its inputs and decisions with their types, as rule-engine's DmnModelInfo reads them. */
export const parseDmn = (xml: string): DmnModel => {
  const definitions = (parser.parse(xml) as XmlNode).definitions as XmlNode | undefined;
  if (!definitions) {
    throw new Error('Not a DMN file');
  }
  const items = new Map(nodes(definitions.itemDefinition).map(item => [attribute(item, 'name') ?? '', item]));
  const types = new TypeReader(items);
  const inputData = nodes(definitions.inputData);
  const inputNames = new Map(inputData.map(input => [attribute(input, 'id') ?? '', attribute(input, 'name') ?? '']));
  const inputs = inputData.map(input => ({
    name: attribute(input, 'name') ?? '',
    type: types.of(attribute(input.variable as XmlNode, 'typeRef'))
  }));
  const decisionNodes = nodes(definitions.decision);
  const decisionsById = new Map(decisionNodes.map(decision => [attribute(decision, 'id') ?? '', decision]));

  const requiredInputs = (decision: XmlNode, visited: Set<XmlNode>): string[] => {
    if (visited.has(decision)) {
      return [];
    }
    visited.add(decision);
    return nodes(decision.informationRequirement).flatMap(requirement => {
      const input = inputNames.get(idOf(attribute(requirement.requiredInput as XmlNode, 'href')) ?? '');
      if (input) {
        return [input];
      }
      const required = decisionsById.get(idOf(attribute(requirement.requiredDecision as XmlNode, 'href')) ?? '');
      return required ? requiredInputs(required, visited) : [];
    });
  };

  const decisions = decisionNodes.map(decision => ({
    name: attribute(decision, 'name') ?? '',
    requiredInputs: [...new Set(requiredInputs(decision, new Set()))],
    outputs: outputs(decision, types)
  }));
  return { inputs, decisions };
};
