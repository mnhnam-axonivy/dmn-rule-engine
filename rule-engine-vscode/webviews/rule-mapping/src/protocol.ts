import type { NotificationType } from 'vscode-messenger-common';

// keep in sync with extension/src/rule-mapping/rule-mapping-protocol.ts

/** A Business Rule Task as its process file has it: the decision it evaluates and the objects of its mapping. */
export type RuleTask = { pid: string; name: string; decision?: string; inputObject?: string; outputObject?: string };

export type ViewState = { kind: 'noDesigner' } | { kind: 'noRuleTask' } | { kind: 'ruleTask'; process: string; task: RuleTask };

export const StateNotification: NotificationType<ViewState> = { method: 'ruleMapping/state' };
export const ReadyNotification: NotificationType<void> = { method: 'ruleMapping/ready' };
