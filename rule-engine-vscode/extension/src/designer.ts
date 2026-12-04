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

/** What this extension uses of the exports of the Designer, see extension/src/api/designer-api.ts of vscode-designer. */
export type DesignerApi = {
  /** Fires when the selection of the active process editor changes: its first selected element, or undefined. */
  onDidChangeSelectedElement: Event<ProcessElement | undefined>;
  /**
   * The data classes of a project and of the projects it requires, as the engine compiled them.
   *
   * @throws while the engine does not run or does not know the project
   */
  dataClasses(projectDirectory: string): Promise<EngineDataClass[]>;
};

const isDesignerApi = (exports: unknown): exports is DesignerApi => {
  const api = exports as Partial<DesignerApi> | undefined;
  return typeof api?.onDidChangeSelectedElement === 'function' && typeof api.dataClasses === 'function';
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
