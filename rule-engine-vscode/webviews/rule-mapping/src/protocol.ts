import type { NotificationType } from 'vscode-messenger-common';

// keep in sync with extension/src/rule-mapping/rule-mapping-protocol.ts

export type ProblemCode = 'noObject' | 'noField' | 'notAField' | 'objectNotAField' | 'wrongType' | 'missingComponent' | 'notInModel';
export type Problem = { severity: 'error' | 'warning'; code: ProblemCode; params: Record<string, string> };

/**
 * Where an input comes from or a result goes in the object of the task, by its name: the field of its name, the object
 * itself, the field named like its decision for the whole result, or the fields named like the entries of a structure;
 * a calculation cannot be checked here; without an object, a result is not written.
 */
export type Fallback =
  { kind: 'field' | 'itself' | 'whole' | 'entries' | 'calculation'; target: string } | { kind: 'notWritten' } | { kind: 'none' };

/** An input or a result: where it comes from or goes, and what would fail when the task runs. */
export type MappingRow = { key: string; name: string; type: string; fallback: Fallback; problems: Problem[] };

export type ViewMessageCode = 'noDecision' | 'noModel' | 'noDecisionInModel' | 'unreadableModel';

export type MappingView = {
  name: string;
  process: string;
  pid: string;
  /** The decision the task evaluates, e.g. invoice-discount#invoice_discount; empty if it has none. */
  decision: string;
  /** The object the inputs come from, e.g. in.invoice, and the object the results go to; empty if not chosen. */
  inputObject: string;
  outputObject: string;
  readonly: boolean;
  inputs: MappingRow[];
  results: MappingRow[];
  /** Field paths of the process data, as suggestions. */
  fields: string[];
  message?: { code: ViewMessageCode; params: Record<string, string> };
};

/** A DMN Rule of the process, i.e. a Business Rule Task: a tab of the view. */
export type RuleTab = { pid: string; name: string };

export type ViewState =
  | { kind: 'noRuleTask' }
  | { kind: 'noDesigner' }
  | { kind: 'loading' }
  | { kind: 'error'; message: string }
  | { kind: 'mapping'; view: MappingView; rules: RuleTab[] };

/** The object of the inputs or of the results: an empty value removes it. */
export type MappingChange = { key: 'input' | 'output'; value: string };

export const StateNotification: NotificationType<ViewState> = { method: 'ruleMapping/state' };
export const ReadyNotification: NotificationType<void> = { method: 'ruleMapping/ready' };
export const SetMappingNotification: NotificationType<MappingChange> = { method: 'ruleMapping/set' };
/** Another DMN Rule of the process, by its pid. */
export const SelectRuleNotification: NotificationType<string> = { method: 'ruleMapping/selectRule' };
