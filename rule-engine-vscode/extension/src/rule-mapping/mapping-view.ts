import { typeLabel, type DmnDecision, type DmnModel, type DmnType, type DmnVariable } from './dmn-model';
import { checkType, fieldOf, fieldPaths, holdsItself, isFieldPath, typeOfPath, type VariableInfo } from './java-type-check';
import type { Fallback, MappingRow, MappingView, Problem, ViewMessageCode } from './rule-mapping-protocol';

// as Conf and FeelNames of rule-engine name them

/** The program of a Business Rule Task, see BusinessRuleTask of rule-engine. */
export const RULE_TASK_CLASS = 'com.axonivy.utils.rule.engine.BusinessRuleTask';
const DECISION = 'decision';
const INPUT = 'input';
const OUTPUT = 'output';
const SEPARATOR = '#';
const RESERVED_SUFFIX = '_';
// prettier-ignore
const KEYWORDS = new Set([
  'and', 'between', 'else', 'every', 'external', 'false', 'for', 'function', 'if', 'in', 'instance',
  'not', 'null', 'of', 'or', 'return', 'satisfies', 'some', 'then', 'true'
]);

/** The key of the object the inputs come from, and of the object the results go to. */
export const OBJECT_KEYS = [INPUT, OUTPUT];

/** The decision a task evaluates: model#decision, or model for all of its decisions; the first one if it has several. */
export type Choice = { choice: string; model: string; decision?: string };

export const parseChoice = (value?: string): Choice | undefined => {
  const choice = value?.split(/[,\n]/)[0]?.trim();
  if (!choice) {
    return undefined;
  }
  const at = choice.indexOf(SEPARATOR);
  return at < 0 ? { choice, model: choice } : { choice, model: choice.slice(0, at), decision: choice.slice(at + 1) };
};

/** @returns the field name a FEEL name was derived from, e.g. function for function_ */
export const toFieldName = (feelName: string) => {
  const stripped = feelName.endsWith(RESERVED_SUFFIX) ? feelName.slice(0, -RESERVED_SUFFIX.length) : undefined;
  return stripped && KEYWORDS.has(stripped) ? stripped : feelName;
};

/** The element and where its model comes from. */
export type RuleTaskSource = {
  name: string;
  process: string;
  pid: string;
  userConfig: Record<string, string>;
  readonly: boolean;
  /** The model of the chosen decision; undefined if its file is not found, unreadable if it cannot be read. */
  model?: DmnModel | 'unreadable';
};

const error = (code: Problem['code'], params: Record<string, string>): Problem => ({ severity: 'error', code, params });

/** A type problem names the field it is about: the target of the row, or a component in it. */
const located = (problems: Problem[], target: string): Problem[] =>
  problems.map(problem =>
    problem.code === 'wrongType'
      ? { ...problem, params: { ...problem.params, field: problem.params.at ? `${target}.${problem.params.at}` : target } }
      : problem
  );
const configured = (value?: string) => value?.trim() ?? '';
const NONE: Fallback = { kind: 'none' };

/** The object the inputs or the results go by name: its declared type, or why it has none. */
type MappingObject = { path: string; type?: string; calculation: boolean };

const mappingObject = (path: string, info: VariableInfo): MappingObject | undefined =>
  path ? { path, type: typeOfPath(path, info), calculation: !isFieldPath(path) } : undefined;

/** As InputMapping of rule-engine reads an input from the object. */
const inputRow = (input: DmnVariable, single: boolean, object: MappingObject | undefined, info: VariableInfo): MappingRow => {
  const row = { key: `input.${input.name}`, name: input.name, type: typeLabel(input.type) };
  const field = toFieldName(input.name);
  if (!object) {
    return { ...row, fallback: NONE, problems: [error('noObject', {})] };
  }
  if (object.calculation) {
    return { ...row, fallback: { kind: 'calculation', target: object.path }, problems: [] };
  }
  if (!object.type) {
    return { ...row, fallback: NONE, problems: [error('objectNotAField', { object: object.path })] };
  }
  const fieldType = fieldOf(object.type, field, info);
  if (fieldType) {
    return {
      ...row,
      fallback: { kind: 'field', target: `${object.path}.${field}` },
      problems: located(checkType(input.type, fieldType, info, true), `${object.path}.${field}`)
    };
  }
  if (single) {
    return {
      ...row,
      fallback: { kind: 'itself', target: object.path },
      problems: located(checkType(input.type, object.type, info, true), object.path)
    };
  }
  return { ...row, fallback: NONE, problems: [error('noField', { object: object.path, field })] };
};

/** A table with several output columns gives a row of them. */
const resultType = (decision: DmnDecision): DmnType =>
  decision.outputs.length === 1 && decision.outputs[0]
    ? decision.outputs[0].type
    : { kind: 'structure', components: decision.outputs.map(({ name, type }) => ({ name, type })) };

/** As ResultMapping of rule-engine writes a result into the object. */
const resultFallback = (
  decision: DmnDecision,
  output: DmnVariable,
  onlyDecision: boolean,
  object: MappingObject | undefined,
  info: VariableInfo
): { fallback: Fallback; problems: Problem[] } => {
  if (!object) {
    return { fallback: { kind: 'notWritten' }, problems: [] };
  }
  if (!object.type) {
    return { fallback: NONE, problems: [error('objectNotAField', { object: object.path })] };
  }
  const entryField = (name: string) => ({
    target: `${object.path}.${toFieldName(name)}`,
    type: fieldOf(object.type ?? '', toFieldName(name), info)
  });
  const whole = entryField(decision.name);
  if (whole.type) {
    const several = decision.outputs.length > 1;
    const type = several ? fieldOf(whole.type, toFieldName(output.name), info) : whole.type;
    const target = several ? `${whole.target}.${toFieldName(output.name)}` : whole.target;
    return type
      ? { fallback: { kind: 'whole', target }, problems: located(checkType(output.type, type, info), target) }
      : { fallback: NONE, problems: [error('missingComponent', { dataClass: whole.type, component: toFieldName(output.name) })] };
  }
  const type = resultType(decision);
  if (type.kind === 'structure') {
    if (decision.outputs.length > 1) {
      const entry = entryField(output.name);
      return entry.type
        ? { fallback: { kind: 'field', target: entry.target }, problems: located(checkType(output.type, entry.type, info), entry.target) }
        : { fallback: NONE, problems: [error('noField', { object: object.path, field: toFieldName(output.name) })] };
    }
    return { fallback: { kind: 'entries', target: object.path }, problems: located(checkType(type, object.type, info), object.path) };
  }
  if (onlyDecision && holdsItself(object.type)) {
    return { fallback: { kind: 'itself', target: object.path }, problems: located(checkType(type, object.type, info), object.path) };
  }
  return { fallback: NONE, problems: [error('noField', { object: object.path, field: toFieldName(decision.name) })] };
};

/**
 * The inputs and the results of the decision a Business Rule Task evaluates, each with the field it reads or fills in
 * the object of the task, by its name, as rule-engine maps them when the task runs.
 */
export const mappingView = (source: RuleTaskSource, info: VariableInfo): MappingView => {
  const { userConfig } = source;
  const choice = parseChoice(userConfig[DECISION]);
  const view: MappingView = {
    name: source.name,
    process: source.process,
    pid: source.pid,
    decision: choice?.choice ?? '',
    inputObject: configured(userConfig[INPUT]),
    outputObject: configured(userConfig[OUTPUT]),
    readonly: source.readonly,
    inputs: [],
    results: [],
    fields: fieldPaths(info)
  };
  const message = (code: ViewMessageCode, params: Record<string, string> = {}) => ({ ...view, message: { code, params } });
  if (!choice) {
    return message('noDecision');
  }
  if (!source.model) {
    return message('noModel', { model: choice.model });
  }
  if (source.model === 'unreadable') {
    return message('unreadableModel', { model: choice.model });
  }
  const { model } = source;
  const decisions = choice.decision ? model.decisions.filter(decision => decision.name === choice.decision) : model.decisions;
  if (choice.decision && decisions.length === 0) {
    return message('noDecisionInModel', { decision: choice.decision, model: choice.model });
  }
  const inputNames = choice.decision ? (decisions[0]?.requiredInputs ?? []) : model.inputs.map(input => input.name);
  const inputs = inputNames.map(
    (name): DmnVariable => model.inputs.find(input => input.name === name) ?? { name, type: { kind: 'other' } }
  );
  const inputObject = mappingObject(view.inputObject, info);
  const outputObject = mappingObject(view.outputObject, info);
  return {
    ...view,
    inputs: inputs.map(input => inputRow(input, inputs.length === 1, inputObject, info)),
    results: decisions.flatMap(decision =>
      decision.outputs.map((output): MappingRow => ({
        key: `result.${decision.name}.${output.name}`,
        name: choice.decision || output.name === decision.name ? output.name : `${decision.name}.${output.name}`,
        type: typeLabel(output.type),
        ...resultFallback(decision, output, decisions.length === 1, outputObject, info)
      }))
    )
  };
};
