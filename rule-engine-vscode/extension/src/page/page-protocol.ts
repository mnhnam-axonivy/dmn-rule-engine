import type { NotificationType, RequestType } from 'vscode-messenger-common';

// keep in sync with webviews/dmn-rule-page/src/protocol.ts

/** A field with its type without packages; used when it can be a column of the decision table. */
export type PageField = { name: string; type: string; used: boolean };
/** An object of the process data of the task, e.g. in.invoice, with its data class and the fields of it. */
export type PageObject = { path: string; dataClass: string; namespace: string; fields: PageField[] };
export type PageData = { model: string; objects: PageObject[] };
/** The input and the output object by their paths, e.g. in.invoice. */
export type Selection = { input: string; output: string };
export type ApplyResult = { error?: string };

export const PageDataRequest: RequestType<void, PageData> = { method: 'dmnRulePage/data' };
export const ApplyRequest: RequestType<Selection, ApplyResult> = { method: 'dmnRulePage/apply' };
export const SkipNotification: NotificationType<void> = { method: 'dmnRulePage/skip' };
