import { beforeEach, describe, expect, test, vi } from 'vitest';
import { designerApi, type DesignerApi, type EngineDataClass } from '../designer';
import engineDataClasses from '../dmn/fixtures/rule-engine-test-data-classes.json';
import { toDataClasses } from './data-class';
import { dmnObjects } from './java-objects';
import { projectDataClasses } from './project-data-classes';

vi.mock('vscode', () => ({ l10n: { t: (message: string) => message } }));
vi.mock('../designer', () => ({ designerApi: vi.fn() }));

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
  beforeEach(() => vi.mocked(designerApi).mockReset());

  test('asks the Designer for the data classes of the project', async () => {
    const dataClasses = vi.fn(async () => [invoice]);
    vi.mocked(designerApi).mockResolvedValue(designer(dataClasses));
    expect((await projectDataClasses('/work/demo')).map(dataClass => dataClass.fullQualifiedName)).toEqual(['com.acme.Invoice']);
    expect(dataClasses).toHaveBeenCalledWith('/work/demo');
  });

  test('none without the API of the Designer, or while its engine cannot answer', async () => {
    await expect(projectDataClasses('/work/demo')).rejects.toThrow('New DMN Rule needs a newer Designer');
    const notRunning = new Error('The Axon Ivy Engine is not running yet.');
    vi.mocked(designerApi).mockResolvedValue(designer(() => Promise.reject(notRunning)));
    await expect(projectDataClasses('/work/demo')).rejects.toBe(notRunning);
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
