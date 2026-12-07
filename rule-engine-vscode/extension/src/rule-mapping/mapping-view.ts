import { typeLabel, type DmnDecision, type DmnModel, type DmnVariable } from './dmn-model';
import { checkType, fieldPaths, isFieldPath, typeOfPath, type VariableInfo } from './java-type-check';
import type { MappingRow, MappingView, Problem, ViewMessageCode } from './rule-mapping-protocol';

// as Conf and FeelNames of rule-engine name them

/** The program of a Business Rule Task, see BusinessRuleTask of rule-engine. */
export const RULE_TASK_CLASS = 'com.axonivy.utils.rule.engine.BusinessRuleTask';
const DECISION = 'decision';
const SEPARATOR = '#';
const RESERVED_SUFFIX = '_';
// prettier-ignore
const KEYWORDS = new Set([
  'and', 'between', 'else', 'every', 'external', 'false', 'for', 'function', 'if', 'in', 'instance',
  'not', 'null', 'of', 'or', 'return', 'satisfies', 'some', 'then', 'true'
]);
const VARIABLE = 'in';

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

/** @returns the key of the process data an input reads, e.g. decision[invoice-discount#invoice_discount].input.invoice */
export const inputKey = (choice: string, input: string) => `${DECISION}[${choice}].input.${input}`;

/** @returns the key of the field a result fills; with all decisions of a model, it names the decision too */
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
const depth = (path: string) => path.split('.').length;

/**
 * A field for a row without a mapping: the field of its name closest to in, else in itself if it fits a structure.
 * Only a proposal: the row is mapped once it is taken.
 */
export const suggestion = (variable: DmnVariable, info: VariableInfo, paths = fieldPaths(info)) => {
  const name = toFieldName(variable.name);
  const named = paths.filter(path => path.endsWith(`.${name}`)).sort((first, second) => depth(first) - depth(second))[0];
  if (named) {
    return named;
  }
  const whole = typeOfPath(VARIABLE, info);
  const fits =
    variable.type.kind === 'structure' && whole && checkType(variable.type, whole, info).every(problem => problem.severity !== 'error');
  return fits ? VARIABLE : '';
};

/** A mapping of an input is a field or a calculation; a field must exist and fit. */
const inputProblems = (input: DmnVariable, value: string, info: VariableInfo): Problem[] => {
  if (!value) {
    return [error('notMapped', {})];
  }
  if (!isFieldPath(value)) {
    return [];
  }
  const type = typeOfPath(value, info);
  return type ? checkType(input.type, type, info, true) : [error('notAField', { path: value })];
};

/** A mapping of a result must be a field that can hold it; a result without one is not written. */
const resultProblems = (output: DmnVariable, value: string, info: VariableInfo): Problem[] => {
  if (!value) {
    return [];
  }
  const type = isFieldPath(value) ? typeOfPath(value, info) : undefined;
  return type ? checkType(output.type, type, info) : [error('notAField', { path: value })];
};

const resultRows = (choice: Choice, decisions: DmnDecision[], source: RuleTaskSource, info: VariableInfo, paths: string[]) =>
  decisions.flatMap(decision =>
    decision.outputs.map((output): MappingRow => {
      const key = outputKey(choice.choice, decision.name, output.name);
      const value = configured(source.userConfig[key]);
      return {
        key,
        name: choice.decision || output.name === decision.name ? output.name : `${decision.name}.${output.name}`,
        type: typeLabel(output.type),
        value,
        suggestion: value ? '' : suggestion(output, info, paths),
        problems: resultProblems(output, value, info)
      };
    })
  );

/**
 * The inputs and the results of the decision a Business Rule Task evaluates, each with its mapping, as rule-engine maps
 * them when the task runs: every input needs one, a result without one is not written.
 */
export const mappingView = (source: RuleTaskSource, info: VariableInfo): MappingView => {
  const choice = parseChoice(source.userConfig[DECISION]);
  const paths = fieldPaths(info);
  const view: MappingView = {
    name: source.name,
    process: source.process,
    pid: source.pid,
    decision: choice?.choice ?? '',
    readonly: source.readonly,
    inputs: [],
    results: [],
    fields: paths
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
  return {
    ...view,
    inputs: inputs.map((input): MappingRow => {
      const key = inputKey(choice.choice, input.name);
      const value = configured(source.userConfig[key]);
      return {
        key,
        name: input.name,
        type: typeLabel(input.type),
        value,
        suggestion: value ? '' : suggestion(input, info, paths),
        problems: inputProblems(input, value, info)
      };
    }),
    results: resultRows(choice, decisions, source, info, paths)
  };
};
