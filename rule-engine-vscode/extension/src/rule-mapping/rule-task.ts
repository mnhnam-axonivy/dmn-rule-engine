import type { RuleTask } from './rule-mapping-protocol';

/** The program of a Business Rule Task, see BusinessRuleTask of rule-engine. */
export const RULE_TASK_CLASS = 'com.axonivy.utils.rule.engine.BusinessRuleTask';

/** An element of a .p.json file, as far as it is read here; an embedded sub process has elements of its own. */
type ElementJson = {
  id?: string;
  type?: string;
  name?: string | string[];
  config?: { javaClass?: string; userConfig?: Record<string, string> };
  elements?: ElementJson[];
};

/** The id of an element in its process file: the pid without the id of the process, e.g. f5 of 19A8D1C0FFEE00A1-f5. */
export const elementId = (pid: string) => pid.slice(pid.indexOf('-') + 1);

const find = (elements: ElementJson[], id: string): ElementJson | undefined => {
  for (const element of elements) {
    const found = element.id === id ? element : find(element.elements ?? [], id);
    if (found) {
      return found;
    }
  }
  return undefined;
};

const nameOf = (name: ElementJson['name']) => (Array.isArray(name) ? name.join(' ') : (name ?? ''));
const configured = (value?: string) => value?.trim() || undefined;

/**
 * @param process the content of a .p.json file
 * @returns the Business Rule Task of the pid in the process; undefined for another element
 */
export const findRuleTask = (process: unknown, pid: string): RuleTask | undefined => {
  const element = find((process as ElementJson | undefined)?.elements ?? [], elementId(pid));
  if (element?.type !== 'ProgramInterface' || element.config?.javaClass !== RULE_TASK_CLASS) {
    return undefined;
  }
  const userConfig = element.config.userConfig ?? {};
  return {
    pid,
    name: nameOf(element.name),
    decision: configured(userConfig.decision),
    inputObject: configured(userConfig.input),
    outputObject: configured(userConfig.output)
  };
};
