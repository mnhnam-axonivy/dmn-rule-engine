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

/** @returns the key of the process data a single input reads, e.g. decision[invoice-discount#invoice_discount].input.invoice */
export const inputKey = (choice: string, input: string) => `${DECISION}[${choice}].input.${input}`;

/** @returns the key of the field a single result fills; with all decisions of a model, it names the decision too */
export const outputKey = (choice: string, decision: string, output: string) =>
  `${DECISION}[${choice}].output.${choice.includes(SEPARATOR) ? output : `${decision}.${output}`}`;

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
const configured = (value?: string) => value?.trim() ?? '';
const NONE: Fallback = { kind: 'none' };

/** The object the inputs or the results go by name: its declared type, or why it has none. */
type MappingObject = { path: string; type?: string; calculation: boolean };

const mappingObject = (path: string, info: VariableInfo): MappingObject | undefined =>
  path ? { path, type: typeOfPath(path, info), calculation: !isFieldPath(path) } : undefined;

/** An own mapping of an input is a field or a calculation; a field must exist and fit. */
const ownInput = (input: DmnVariable, value: string, info: VariableInfo): Problem[] => {
  if (!isFieldPath(value)) {
    return [];
  }
  const type = typeOfPath(value, info);
  return type ? checkType(input.type, type, info, true) : [error('notAField', { path: value })];
};

const inputRow = (
  choice: string,
  input: DmnVariable,
  single: boolean,
  object: MappingObject | undefined,
  source: RuleTaskSource,
  info: VariableInfo
): MappingRow => {
  const key = inputKey(choice, input.name);
  const value = configured(source.userConfig[key]);
  const row = { key, name: input.name, type: typeLabel(input.type), value };
  if (value) {
    return { ...row, fallback: NONE, problems: ownInput(input, value, info) };
  }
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
      problems: checkType(input.type, fieldType, info, true)
    };
  }
  if (single) {
    return { ...row, fallback: { kind: 'itself', target: object.path }, problems: checkType(input.type, object.type, info, true) };
  }
  return { ...row, fallback: NONE, problems: [error('noField', { object: object.path, field })] };
};

/** An own mapping of a result must be a field that can hold it. */
const ownResult = (output: DmnVariable, value: string, info: VariableInfo): Problem[] => {
  const type = isFieldPath(value) ? typeOfPath(value, info) : undefined;
  return type ? checkType(output.type, type, info) : [error('notAField', { path: value })];
};

/** A table with several output columns gives a row of them. */
const resultType = (decision: DmnDecision): DmnType =>
  decision.outputs.length === 1 && decision.outputs[0]
    ? decision.outputs[0].type
    : { kind: 'structure', components: decision.outputs.map(({ name, type }) => ({ name, type })) };

/** As ResultMapping of rule-engine writes a result without an own mapping. */
const resultFallback = (
  decision: DmnDecision,
  output: DmnVariable,
  ownOfDecision: boolean,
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
  if (ownOfDecision) {
    // the other columns of a row
    const entry = entryField(output.name);
    return entry.type
      ? { fallback: { kind: 'field', target: entry.target }, problems: checkType(output.type, entry.type, info) }
      : { fallback: NONE, problems: [error('noField', { object: object.path, field: toFieldName(output.name) })] };
  }
  const whole = entryField(decision.name);
  if (whole.type) {
    const several = decision.outputs.length > 1;
    const type = several ? fieldOf(whole.type, toFieldName(output.name), info) : whole.type;
    const target = several ? `${whole.target}.${toFieldName(output.name)}` : whole.target;
    return type
      ? { fallback: { kind: 'whole', target }, problems: checkType(output.type, type, info) }
      : { fallback: NONE, problems: [error('missingComponent', { dataClass: whole.type, component: toFieldName(output.name) })] };
  }
  const type = resultType(decision);
  if (type.kind === 'structure') {
    if (decision.outputs.length > 1) {
      const entry = entryField(output.name);
      return entry.type
        ? { fallback: { kind: 'field', target: entry.target }, problems: checkType(output.type, entry.type, info) }
        : { fallback: NONE, problems: [error('noField', { object: object.path, field: toFieldName(output.name) })] };
    }
    return { fallback: { kind: 'entries', target: object.path }, problems: checkType(type, object.type, info) };
  }
  if (onlyDecision && holdsItself(object.type)) {
    return { fallback: { kind: 'itself', target: object.path }, problems: checkType(type, object.type, info) };
  }
  return { fallback: NONE, problems: [error('noField', { object: object.path, field: toFieldName(decision.name) })] };
};

const resultRows = (
  choice: Choice,
  decisions: DmnDecision[],
  object: MappingObject | undefined,
  source: RuleTaskSource,
  info: VariableInfo
) =>
  decisions.flatMap(decision => {
    const own = (output: DmnVariable) => configured(source.userConfig[outputKey(choice.choice, decision.name, output.name)]);
    const ownOfDecision = decision.outputs.some(output => own(output));
    return decision.outputs.map((output): MappingRow => {
      const key = outputKey(choice.choice, decision.name, output.name);
      const name = choice.decision || output.name === decision.name ? output.name : `${decision.name}.${output.name}`;
      const row = { key, name, type: typeLabel(output.type), value: own(output) };
      return row.value
        ? { ...row, fallback: NONE, problems: ownResult(output, row.value, info) }
        : { ...row, ...resultFallback(decision, output, ownOfDecision, decisions.length === 1, object, info) };
    });
  });

/**
 * The inputs and the results of the decision a Business Rule Task evaluates, each with its own mapping or where it
 * goes without one, as rule-engine maps them when the task runs.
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
  return {
    ...view,
    inputs: inputs.map(input => inputRow(choice.choice, input, inputs.length === 1, inputObject, source, info)),
    results: resultRows(choice, decisions, mappingObject(view.outputObject, info), source, info)
  };
};
