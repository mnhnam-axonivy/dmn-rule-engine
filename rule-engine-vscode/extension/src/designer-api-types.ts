/**
 * The API of the Axon Ivy Designer for other extensions, version 1:
 *
 * ```ts
 * const designer = extensions.getExtension<DesignerExports>('axonivy.vscode-designer-14');
 * const api = (designer?.isActive ? designer.exports : await designer?.activate())?.getApi(1);
 * ```
 *
 * An extension copies this file unchanged: it has no imports.
 */

/** An element of a process, as the engine addresses it: its application, its project and its pid. */
export type ElementId = { app: string; project: string; pid: string };

/** The configuration of a program element: its Java class and the values of its editor, by their keys. */
export type ProgramConfig = { javaClass: string; userConfig: Record<string, string>; readonly: boolean };

/** A message of the engine about an element. */
export type ValidationMessage = { severity: string; message: string; path: string; code: string };

/** A variable or a field, as the fields of an inscription offer it; the type is its full name, e.g. List<com.acme.Line>. */
export type ProcessDataField = { attribute: string; type: string; simpleType: string; description: string };

/** The process data an element reads: its variables, e.g. in, and the fields of every type they lead to, by type. */
export type ProcessData = { variables: ProcessDataField[]; types: Record<string, ProcessDataField[]> };

/** A project as the engine addresses it: its application and its name. */
export type ProjectContext = { app: string; project: string };

/** A field of a data class; the type is its full name, e.g. List<com.acme.Line>, the simple type as the data class editor shows it. */
export type DataClassField = { name: string; type: string; simpleType: string; description: string };

/** A data class as the engine compiled it. */
export type DataClass = { name: string; fullQualifiedName: string; packageName: string; path: string; fields: DataClassField[] };

export interface DesignerApi {
  /**
   * @returns the configuration of a program element; undefined for any other element
   * @throws while the engine does not run
   */
  programConfig(element: ElementId): Promise<ProgramConfig | undefined>;

  /**
   * Changes values of the configuration of a program element, as an edit in its inscription does: the engine changes
   * the element, and the editor of its process shows the change, not saved yet. An empty value, also one of only
   * whitespace, removes its key, where an edit in the inscription keeps an empty value; the other keys keep their values.
   *
   * @returns the messages of the engine about the element after the change
   * @throws while no editor has the process of the element open, for an element that is no program element or cannot
   * be changed, or while the engine does not run
   */
  updateProgramConfig(element: ElementId, values: Record<string, string | undefined>): Promise<ValidationMessage[]>;

  /**
   * @returns the process data an element reads, as the fields of its inscription offer it
   * @throws while the engine does not run
   */
  processData(element: ElementId): Promise<ProcessData>;

  /**
   * @returns the project of a project directory of the workspace, as the engine addresses it; undefined if it does not
   * know it
   * @throws while the engine does not run, or if it names the project in a way that this Designer cannot read
   */
  project(projectDirectory: string): Promise<ProjectContext | undefined>;

  /**
   * @returns the data classes of a project and of the projects it requires, as the engine compiled them
   * @throws while the engine does not run
   */
  dataClasses(project: ProjectContext): Promise<DataClass[]>;
}

/**
 * What the Designer passes to the command of a button of a program element: the element and the URI of its process
 * file. The button names the extension and its command; the extension has to contribute the command.
 */
export type ProgramButtonArgs = ElementId & { uri: string };

/** The exports of the Designer extension. */
export interface DesignerExports {
  /** @throws for a version that this Designer does not have */
  getApi(version: 1): DesignerApi;
}
