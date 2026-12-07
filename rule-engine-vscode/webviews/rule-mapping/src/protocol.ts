import type { NotificationType } from 'vscode-messenger-common';

// keep in sync with extension/src/rule-mapping/rule-mapping-protocol.ts

export type ProblemCode = 'notMapped' | 'notAField' | 'wrongType' | 'missingComponent' | 'notInModel';
export type Problem = { severity: 'error' | 'warning'; code: ProblemCode; params: Record<string, string> };

/**
 * An input or a result under its configuration key: its mapping, or the empty text. Without a mapping, an input fails
 * the task and a result is not written; the suggestion is a field to map it to, if one is found.
 */
export type MappingRow = { key: string; name: string; type: string; value: string; suggestion: string; problems: Problem[] };

export type ViewMessageCode = 'noDecision' | 'noModel' | 'noDecisionInModel' | 'unreadableModel';

export type MappingView = {
  name: string;
  process: string;
  pid: string;
  /** The decision the task evaluates, e.g. invoice-discount#invoice_discount; empty if it has none. */
  decision: string;
  readonly: boolean;
  inputs: MappingRow[];
  results: MappingRow[];
  /** Field paths of the process data, as suggestions. */
  fields: string[];
  message?: { code: ViewMessageCode; params: Record<string, string> };
};

export type ViewState =
  | { kind: 'noRuleTask' }
  | { kind: 'noDesigner' }
  | { kind: 'loading' }
  | { kind: 'error'; message: string }
  | { kind: 'mapping'; view: MappingView };

/** Mappings by their keys: an empty value removes one. */
export type MappingChange = { values: Record<string, string> };

export const StateNotification: NotificationType<ViewState> = { method: 'ruleMapping/state' };
export const ReadyNotification: NotificationType<void> = { method: 'ruleMapping/ready' };
export const SetMappingNotification: NotificationType<MappingChange> = { method: 'ruleMapping/set' };
