import { listElement } from '../data-classes/java-objects';
import { dmnTypeOf } from '../data-classes/java-types';
import type { FeelType } from '../dmn/dmn-generator';
import type { DmnType } from './dmn-model';
import type { Problem } from './rule-mapping-protocol';

/** The process data of an element as the inscription knows it: variables and the fields of each type. */
export type Variable = { attribute: string; type: string; simpleType?: string; description?: string };
export type VariableInfo = { variables: Variable[]; types: Record<string, Variable[]> };

const PACKAGES_LEFT_OUT = ['java.lang.', 'java.math.', 'ch.ivyteam.ivy.scripting.objects.'];
const TEMPORAL: FeelType[] = ['date', 'time', 'date and time'];

/** As java-types.ts names a type: BigDecimal, Date of Ivy, java.util.Date, List<com.acme.Line>. */
export const shortTypeName = (type: string): string => {
  const start = type.indexOf('<');
  if (start > 0 && type.endsWith('>')) {
    return `${shortTypeName(type.slice(0, start))}<${shortTypeName(type.slice(start + 1, -1))}>`;
  }
  const leftOut = PACKAGES_LEFT_OUT.find(prefix => type.startsWith(prefix) && !type.slice(prefix.length).includes('.'));
  return leftOut ? type.slice(leftOut.length) : type;
};

const simpleName = (type: string) => type.split('<')[0]?.split('.').pop() ?? type;

const FIELD_PATH = /^in(\.[A-Za-z_$][\w$]*)*$/;

/** in, or the variable and the names of fields, e.g. in.invoice.total; anything else is a calculation. */
export const isFieldPath = (expression: string) => FIELD_PATH.test(expression.trim());

/** @returns the declared type of a field path; undefined for a calculation or a path that leads nowhere */
export const typeOfPath = (expression: string, info: VariableInfo) => {
  if (!isFieldPath(expression)) {
    return undefined;
  }
  const [variable, ...names] = expression.trim().split('.');
  let type = info.variables.find(candidate => candidate.attribute === variable)?.type;
  for (const name of names) {
    type = type === undefined ? undefined : info.types[type]?.find(field => field.attribute === name)?.type;
  }
  return type;
};

export const fieldOf = (type: string, name: string, info: VariableInfo) => info.types[type]?.find(field => field.attribute === name)?.type;

/** @returns whether a field of this type is a data class: one with fields */
export const isDataClass = (type: string, info: VariableInfo) => (info.types[type]?.length ?? 0) > 0;

/** @returns whether a field can be a result itself: a value or a list */
export const holdsItself = (type: string) => dmnTypeOf(shortTypeName(type)) !== undefined || listElement(shortTypeName(type)) !== undefined;

/**
 * A result: a date and a date and time are converted to each other. An input gives the parts it has: a date and time
 * gives its date or its time, a date is a date and time at midnight.
 */
const convertible = (java: FeelType, model: FeelType, input: boolean) => {
  if (java === model) {
    return true;
  }
  if (input) {
    return (java === 'date and time' && TEMPORAL.includes(model)) || (java === 'date' && model === 'date and time');
  }
  return java !== 'time' && model !== 'time' && TEMPORAL.includes(java) && TEMPORAL.includes(model);
};

const isMapped = (type: string, info: VariableInfo) =>
  dmnTypeOf(shortTypeName(type)) !== undefined || listElement(shortTypeName(type)) !== undefined || isDataClass(type, info);

const join = (path: string, name: string) => (path ? `${path}.${name}` : name);

/**
 * How the type of a field fits a type of the model, as StructureFit of rule-engine judges it: an error for what the
 * field cannot hold, a warning for a field of a data class the model does not have.
 */
export const checkType = (
  model: DmnType,
  javaType: string,
  info: VariableInfo,
  input = false,
  path = '',
  visited = new Set<string>()
): Problem[] => {
  const found = simpleName(javaType);
  // the component of a structure, e.g. customer.age; empty for the value itself
  const at = path;
  switch (model.kind) {
    case 'value': {
      const java = dmnTypeOf(shortTypeName(javaType));
      return java && convertible(java, model.name, input)
        ? []
        : [{ severity: 'error', code: 'wrongType', params: { at, found, needed: model.name } }];
    }
    case 'list': {
      const element = listElement(shortTypeName(javaType));
      if (element === undefined) {
        return [{ severity: 'error', code: 'wrongType', params: { at, found, needed: 'list' } }];
      }
      // the element type with its package, for a data class
      const start = javaType.indexOf('<');
      const fullElement = start > 0 ? javaType.slice(start + 1, -1) : element;
      return checkType(model.element, fullElement, info, input, path, visited);
    }
    case 'structure': {
      if (!isDataClass(javaType, info)) {
        return [{ severity: 'error', code: 'wrongType', params: { at, found, needed: 'structure' } }];
      }
      const key = `${javaType} ${model.name ?? path}`;
      if (visited.has(key)) {
        return [];
      }
      visited.add(key);
      const fields = info.types[javaType] ?? [];
      const problems = model.components.flatMap(component => {
        const field = fields.find(candidate => candidate.attribute === component.name);
        return field
          ? checkType(component.type, field.type, info, input, join(path, component.name), visited)
          : [
              {
                severity: 'error',
                code: 'missingComponent',
                params: { dataClass: found, component: join(path, component.name) }
              } as Problem
            ];
      });
      const extra = fields
        .filter(field => !model.components.some(component => component.name === field.attribute) && isMapped(field.type, info))
        .map(
          field =>
            ({ severity: 'warning', code: 'notInModel', params: { dataClass: found, field: join(path, field.attribute) } }) as Problem
        );
      return [...problems, ...extra];
    }
    default:
      return [];
  }
};

/** The field paths of the process data, down to a few levels, as suggestions for a mapping. */
export const fieldPaths = (info: VariableInfo, maxDepth = 3) => {
  const paths: string[] = [];
  const walk = (path: string, type: string, depth: number, parents: string[]) => {
    for (const field of info.types[type] ?? []) {
      const fieldPath = `${path}.${field.attribute}`;
      paths.push(fieldPath);
      if (depth < maxDepth && !parents.includes(field.type)) {
        walk(fieldPath, field.type, depth + 1, [...parents, field.type]);
      }
    }
  };
  for (const variable of info.variables.filter(candidate => candidate.attribute === 'in')) {
    paths.push(variable.attribute);
    walk(variable.attribute, variable.type, 1, [variable.type]);
  }
  return paths;
};
