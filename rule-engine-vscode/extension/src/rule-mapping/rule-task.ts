/** An element of a .p.json file, as far as it is read here; an embedded sub process has elements of its own. */
type ElementJson = { id?: string; name?: string | string[]; elements?: ElementJson[] };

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

/**
 * @param process the content of a .p.json file
 * @returns the name of the element of the pid, its lines joined; undefined if the process has no such element
 */
export const elementName = (process: unknown, pid: string): string | undefined => {
  const element = find((process as ElementJson | undefined)?.elements ?? [], elementId(pid));
  if (!element) {
    return undefined;
  }
  return Array.isArray(element.name) ? element.name.join(' ') : (element.name ?? '');
};
