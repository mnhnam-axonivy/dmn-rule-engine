import type { VariableInfo } from '../rule-mapping/java-type-check';
import type { JavaField } from './java-objects';

/** A data class, its field types as the engine names them, e.g. BigDecimal, com.acme.Customer or List<com.acme.Line>. */
export type DataClass = { fullQualifiedName: string; name: string; namespace: string; fields: JavaField[] };

/** An object of the process data with a data class: in, or a field of a data class, e.g. in.invoice. */
export type ProcessObject = { path: string; dataClass: string };

const VARIABLE = 'in';

/** The data classes of the process data, as the page and the DMN file use them: every type with fields that in leads to. */
export const processDataClasses = (info: VariableInfo): DataClass[] =>
  Object.entries(info.types).map(([fullQualifiedName, fields]) => {
    const at = fullQualifiedName.lastIndexOf('.');
    return {
      fullQualifiedName,
      name: fullQualifiedName.slice(at + 1),
      namespace: at < 0 ? '' : fullQualifiedName.slice(0, at),
      fields: fields.map(field => ({ name: field.attribute, type: field.type }))
    };
  });

/** in and the fields of a data class it leads to, down to a few levels; a data class met again is not entered. */
export const processObjects = (info: VariableInfo, maxDepth = 4): ProcessObject[] => {
  const objects: ProcessObject[] = [];
  const walk = (path: string, dataClass: string, depth: number, parents: string[]) => {
    objects.push({ path, dataClass });
    if (depth >= maxDepth) {
      return;
    }
    for (const field of info.types[dataClass] ?? []) {
      if (info.types[field.type] && !parents.includes(field.type)) {
        walk(`${path}.${field.attribute}`, field.type, depth + 1, [...parents, field.type]);
      }
    }
  };
  info.variables
    .filter(variable => variable.attribute === VARIABLE && info.types[variable.type])
    .forEach(variable => walk(variable.attribute, variable.type, 0, [variable.type]));
  return objects;
};
