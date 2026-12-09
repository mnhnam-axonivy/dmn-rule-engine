import type { DataClass as EngineDataClass } from '../designer';
import type { JavaField } from './java-objects';

/** A data class, its field types as the engine names them, e.g. BigDecimal, com.acme.Customer or List<com.acme.Line>. */
export type DataClass = { fullQualifiedName: string; name: string; namespace: string; fields: JavaField[] };

/** The data classes the Designer answers, as the page and the DMN file use them. */
export const toDataClasses = (dataClasses: EngineDataClass[]): DataClass[] =>
  dataClasses.map(({ fullQualifiedName, name, packageName, fields }) => ({
    fullQualifiedName,
    name,
    namespace: packageName,
    fields: fields.map(field => ({ name: field.name, type: field.type }))
  }));
