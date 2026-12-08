import { l10n } from 'vscode';
import { designerApi } from '../designer';
import { toDataClasses } from './data-class';

/**
 * The data classes of the project and of the projects it requires, as the engine compiled them: the Designer asks its
 * engine, as the process editor does.
 *
 * @throws while the Designer does not share them, its engine does not run, or does not know the project
 */
export const projectDataClasses = async (projectDirectory: string) => {
  const api = await designerApi();
  if (!api?.project || !api.dataClasses) {
    throw new Error(l10n.t('The Axon Ivy Designer does not share the data classes of its engine: New DMN Rule needs a newer Designer.'));
  }
  const project = await api.project(projectDirectory);
  if (!project) {
    throw new Error(l10n.t('The Axon Ivy Engine does not know the project {0}.', projectDirectory));
  }
  return toDataClasses(await api.dataClasses(project));
};
