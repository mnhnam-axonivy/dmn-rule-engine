import type { DataClass, ProcessObject } from '../data-classes/data-class';
import { dmnObjects, type JavaField } from '../data-classes/java-objects';
import { generateDmn } from '../dmn/dmn-generator';
import type { PageObject } from './page-protocol';

const javaTypes = (dataClasses: DataClass[]) =>
  new Map<string, JavaField[]>(dataClasses.map(dataClass => [dataClass.fullQualifiedName, dataClass.fields]));

/** List<com.acme.Line> is List<Line>. */
export const simpleTypeName = (type: string) => type.replace(/(?:[\w$]+\.)+([\w$]+)/g, '$1');

/** The objects of the process data with their data classes; a field is used when it can be a column, as the DMN file is written. */
export const pageObjects = (objects: ProcessObject[], dataClasses: DataClass[]): PageObject[] => {
  const types = javaTypes(dataClasses);
  return objects.flatMap(({ path, dataClass: fullQualifiedName }) => {
    const dataClass = dataClasses.find(candidate => candidate.fullQualifiedName === fullQualifiedName);
    if (!dataClass) {
      return [];
    }
    const usedFields = new Set(
      dmnObjects(types, [fullQualifiedName])
        .get(fullQualifiedName)
        ?.fields.map(field => field.name)
    );
    return [
      {
        path,
        dataClass: dataClass.name,
        namespace: dataClass.namespace,
        fields: dataClass.fields.map(field => ({ name: field.name, type: simpleTypeName(field.type), used: usedFields.has(field.name) }))
      }
    ];
  });
};

/** The DMN file of the rule, or the data class without a field that can be a column. */
export const ruleDmn = (model: string, input: string, output: string, dataClasses: DataClass[]) => {
  const objects = dmnObjects(javaTypes(dataClasses), [input, output]);
  const withoutFields = [input, output].find(dataClass => !objects.has(dataClass));
  if (withoutFields) {
    return { withoutFields };
  }
  const description = `Created with New DMN Rule. Input: ${input}. Output: ${output}.`;
  return { dmn: generateDmn({ model, input, output, objects: [...objects.values()], description }) };
};
