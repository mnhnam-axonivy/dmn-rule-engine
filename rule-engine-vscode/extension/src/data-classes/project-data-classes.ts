import type { DesignerApi, ProjectContext } from '../designer';
import { toDataClasses } from './data-class';

/** The data classes of the project and of the projects it requires, as the engine of the Designer compiled them. */
export const projectDataClasses = async (designer: DesignerApi, context: ProjectContext) =>
  toDataClasses(await designer.dataClasses(context));
