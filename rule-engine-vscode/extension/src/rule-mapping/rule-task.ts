/** An element of a .p.json file, as far as it is read here; an embedded sub process has elements of its own. */
type ElementJson = { id?: string; name?: string | string[]; elements?: ElementJson[] };

// a Business Rule Task is named with its type in the first line, e.g. Business Rule Task / invoice-discount
const TYPE_LINE = 'Business Rule Task';

const allElements = (elements: ElementJson[]): ElementJson[] =>
  elements.flatMap(element => [element, ...allElements(element.elements ?? [])]);

/**
 * @param process the content of a .p.json file
 * @returns the name of the DMN Rule of the pid, the lines of its name without the line of its type, else its id;
 * undefined if the process has no such element
 */
export const ruleName = (process: unknown, pid: string): string | undefined => {
  const json = process as { id?: unknown; elements?: ElementJson[] } | undefined;
  const element = allElements(json?.elements ?? []).find(candidate => `${String(json?.id)}-${candidate.id}` === pid);
  if (!element) {
    return undefined;
  }
  const lines = Array.isArray(element.name) ? element.name : [element.name ?? ''];
  return (
    lines
      .map(line => line.trim())
      .filter(line => line && line !== TYPE_LINE)
      .join(' ') ||
    (element.id ?? '')
  );
};
