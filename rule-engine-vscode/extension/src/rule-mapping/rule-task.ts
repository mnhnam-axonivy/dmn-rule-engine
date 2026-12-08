import { RULE_TASK_CLASS } from './mapping-view';
import type { RuleTab } from './rule-mapping-protocol';

/** An element of a .p.json file, as far as it is read here; an embedded sub process has elements of its own. */
type ElementJson = { id?: string; name?: string | string[]; config?: { javaClass?: unknown }; elements?: ElementJson[] };

// a Business Rule Task is named with its type in the first line, e.g. Business Rule Task / invoice-discount
const TYPE_LINE = 'Business Rule Task';

const allElements = (elements: ElementJson[]): ElementJson[] =>
  elements.flatMap(element => [element, ...allElements(element.elements ?? [])]);

/** The name of a DMN Rule: the lines of the name of its element without the line of its type; else its id. */
const ruleName = (element: ElementJson) => {
  const lines = Array.isArray(element.name) ? element.name : [element.name ?? ''];
  return (
    lines
      .map(line => line.trim())
      .filter(line => line && line !== TYPE_LINE)
      .join(' ') ||
    (element.id ?? '')
  );
};

/**
 * @param process the content of a .p.json file
 * @returns the DMN Rules of the process, i.e. its Business Rule Tasks, in the order of the file, also those of its
 * embedded sub processes
 */
export const ruleElements = (process: unknown): RuleTab[] => {
  const json = process as { id?: unknown; elements?: ElementJson[] } | undefined;
  const processId = json?.id;
  if (typeof processId !== 'string') {
    return [];
  }
  return allElements(json?.elements ?? [])
    .filter(element => element.id && element.config?.javaClass === RULE_TASK_CLASS)
    .map(element => ({ pid: `${processId}-${element.id}`, name: ruleName(element) }));
};
