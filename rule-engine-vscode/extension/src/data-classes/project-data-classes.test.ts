import { describe, expect, test, vi } from 'vitest';
import type { DesignerApi, EngineDataClass } from '../designer';
import engineDataClasses from '../dmn/fixtures/rule-engine-test-data-classes.json';
import { toDataClasses } from './data-class';
import { dmnObjects } from './java-objects';
import { projectDataClasses } from './project-data-classes';

/** A Designer that answers the data classes, nothing else. */
const designer = (dataClasses: DesignerApi['dataClasses']): DesignerApi => ({
  onDidChangeSelectedElement: vi.fn(),
  dataClasses,
  programConfig: vi.fn(),
  saveProgramConfig: vi.fn(),
  processData: vi.fn()
});

const invoice: EngineDataClass = {
  name: 'Invoice',
  fullQualifiedName: 'com.acme.Invoice',
  packageName: 'com.acme',
  path: 'dataclass/com/acme/Invoice.d.json',
  fields: [
    { name: 'orderAmount', type: 'BigDecimal', simpleType: 'BigDecimal', description: 'with taxes' },
    { name: 'lines', type: 'List<com.acme.Line>', simpleType: 'List<Line>', description: '' }
  ]
};

test('toDataClasses: the data classes of the engine with the field types it names', () => {
  expect(toDataClasses([invoice])).toEqual([
    {
      fullQualifiedName: 'com.acme.Invoice',
      name: 'Invoice',
      namespace: 'com.acme',
      fields: [
        { name: 'orderAmount', type: 'BigDecimal' },
        { name: 'lines', type: 'List<com.acme.Line>' }
      ]
    }
  ]);
});

describe('projectDataClasses', () => {
  const task = { app: 'Developer-rules', project: 'rule-engine-demo' };

  test('asks the Designer for the data classes of the project of the task', async () => {
    const dataClasses = vi.fn(async () => [invoice]);
    expect((await projectDataClasses(designer(dataClasses), task)).map(dataClass => dataClass.fullQualifiedName)).toEqual([
      'com.acme.Invoice'
    ]);
    expect(dataClasses).toHaveBeenCalledWith(task);
  });

  test('none while its engine cannot answer', async () => {
    const notRunning = new Error('The Axon Ivy Engine is not running yet.');
    await expect(
      projectDataClasses(
        designer(() => Promise.reject(notRunning)),
        task
      )
    ).rejects.toBe(notRunning);
  });
});

test('the data classes of the engine resolve into DMN objects across projects', () => {
  const dataClasses = toDataClasses(engineDataClasses);
  const objects = dmnObjects(new Map(dataClasses.map(dataClass => [dataClass.fullQualifiedName, dataClass.fields])), [
    'com.axonivy.utils.rule.engine.test.Customer'
  ]);
  expect(objects.get('com.axonivy.utils.rule.engine.test.Customer')?.fields).toEqual([
    { name: 'address', type: { dataClass: 'com.axonivy.utils.rule.engine.test.Address' } },
    { name: 'age', type: 'number' },
    { name: 'birthday', type: 'date' },
    { name: 'lastContact', type: 'date and time' },
    { name: 'name', type: 'string' },
    // segment, an enum, is no column
    { name: 'tags', type: { listOf: 'string' } },
    { name: 'vip', type: 'boolean' }
  ]);
});
