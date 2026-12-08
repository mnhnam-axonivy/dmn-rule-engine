import { extensions, type Event } from 'vscode';

/** The Axon Ivy Designer, see the extensionDependencies of package.json. */
export const DESIGNER_EXTENSION = 'axonivy.vscode-designer-14';

/** An element of a process and the .p.json file of its process, as the Designer shares it. */
export type ProcessElement = { app: string; project: string; pid: string; uri: string };

/** A data class as the engine compiled it, its field types as the data class editor names them. */
export type EngineDataClass = {
  name: string;
  fullQualifiedName: string;
  packageName: string;
  path: string;
  fields: { name: string; type: string; simpleType: string; description: string }[];
};

/** The configuration of a program element: its Java class and the values of its editor, by their keys. */
export type ProgramConfig = { javaClass: string; userConfig: Record<string, string>; readonly: boolean };

/** The process data an element reads: the variables, e.g. in, and the fields of every type they lead to. */
export type ProcessData = {
  variables: { attribute: string; type: string; simpleType?: string; description?: string }[];
  types: Record<string, { attribute: string; type: string; simpleType?: string; description?: string }[]>;
};

/** A project as the engine names it, e.g. the one of a process element. */
export type ProjectContext = { app: string; project: string };

/** What this extension uses of the exports of the Designer, see extension/src/api/designer-api.ts of vscode-designer. */
export type DesignerApi = {
  /** Fires when the selection of the active process editor changes: its first selected element, or undefined. */
  onDidChangeSelectedElement: Event<ProcessElement | undefined>;
  /**
   * The data classes of a project and of the projects it requires, as the engine compiled them.
   *
   * @throws while the engine does not run
   */
  dataClasses(context: ProjectContext): Promise<EngineDataClass[]>;
  /** @returns the configuration of a program element; undefined for another element */
  programConfig(element: ProcessElement): Promise<ProgramConfig | undefined>;
  /** Saves values into the configuration of a program element: an empty value removes its key, the others keep theirs. */
  saveProgramConfig(element: ProcessElement, values: Record<string, string | undefined>): Promise<unknown[]>;
  /** The process data an element reads, as the fields of its editor see it. */
  processData(element: ProcessElement): Promise<ProcessData>;
};

const isDesignerApi = (exports: unknown): exports is DesignerApi => {
  const api = exports as Partial<DesignerApi> | undefined;
  return (['onDidChangeSelectedElement', 'dataClasses', 'programConfig', 'saveProgramConfig', 'processData'] as const).every(
    name => typeof api?.[name] === 'function'
  );
};

/** @returns the API of the Designer; undefined for a Designer without it */
export const designerApi = async (): Promise<DesignerApi | undefined> => {
  const designer = extensions.getExtension(DESIGNER_EXTENSION);
  if (!designer) {
    return undefined;
  }
  const exports: unknown = designer.isActive ? designer.exports : await designer.activate();
  return isDesignerApi(exports) ? exports : undefined;
};
