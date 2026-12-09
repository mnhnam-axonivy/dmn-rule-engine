import { readFileSync } from 'fs';
import { describe, expect, test } from 'vitest';
import engineDataClasses from '../dmn/fixtures/rule-engine-test-data-classes.json';
import { parseDmn, type DmnModel } from './dmn-model';
import type { VariableInfo } from './java-type-check';
import { mappingView, OBJECT_KEYS, parseChoice, toFieldName, type RuleTaskSource } from './mapping-view';

const number = { kind: 'value', name: 'number' } as const;
const string = { kind: 'value', name: 'string' } as const;

// in: com.acme.Data with a customer and a recommendation
const field = (attribute: string, type: string) => ({ attribute, type });
const info: VariableInfo = {
  variables: [field('in', 'com.acme.Data')],
  types: {
    'com.acme.Data': [
      field('customer', 'com.acme.Customer'),
      field('amount', 'Number'),
      field('points', 'Integer'),
      field('recommendation', 'com.acme.Recommendation')
    ],
    'com.acme.Customer': [field('age', 'Integer'), field('name', 'String')],
    'com.acme.Recommendation': [field('product', 'String'), field('score', 'Double')]
  }
};

// a decision offer of the inputs age and name with two output columns, one row
const model: DmnModel = {
  inputs: [
    { name: 'age', type: number },
    { name: 'name', type: string }
  ],
  decisions: [
    {
      name: 'offer',
      requiredInputs: ['age', 'name'],
      outputs: [
        { name: 'product', type: string },
        { name: 'score', type: number }
      ]
    }
  ]
};

const source = (userConfig: Record<string, string>, more: Partial<RuleTaskSource> = {}): RuleTaskSource => ({
  name: 'Business Rule Task offer',
  process: 'RuleTest',
  pid: '19A8D1C0FFEE00A1-b1',
  userConfig: { decision: 'offers#offer', ...userConfig },
  readonly: false,
  model,
  ...more
});

const rows = (userConfig: Record<string, string>) => mappingView(source(userConfig), info);

describe('the configuration, as Conf and FeelNames of rule-engine name it', () => {
  test('parseChoice: a decision of a model, or all of them', () => {
    expect(parseChoice('offers#offer')).toEqual({ choice: 'offers#offer', model: 'offers', decision: 'offer' });
    expect(parseChoice('offers')).toEqual({ choice: 'offers', model: 'offers' });
    expect(parseChoice(' offers#offer,offers#other')).toEqual({ choice: 'offers#offer', model: 'offers', decision: 'offer' });
    expect(parseChoice('  ')).toBeUndefined();
  });

  test('the view changes the two objects only', () => {
    expect(OBJECT_KEYS).toEqual(['input', 'output']);
  });

  test('toFieldName: a FEEL keyword with its suffix is the field it was derived from', () => {
    expect(toFieldName('function_')).toBe('function');
    expect(toFieldName('amount_')).toBe('amount_');
  });
});

describe('inputs', () => {
  test('each reads the field of the object with its name', () => {
    expect(rows({ input: 'in.customer' }).inputs).toEqual([
      { key: 'input.age', name: 'age', type: 'number', fallback: { kind: 'field', target: 'in.customer.age' }, problems: [] },
      { key: 'input.name', name: 'name', type: 'string', fallback: { kind: 'field', target: 'in.customer.name' }, problems: [] }
    ]);
  });

  test('a field of another type, no object, an object without such a field, or one that is no field', () => {
    const scored = { ...info, types: { ...info.types, 'com.acme.Customer': [field('age', 'String'), field('name', 'String')] } };
    expect(mappingView(source({ input: 'in.customer' }), scored).inputs[0]?.problems).toEqual([
      { severity: 'error', code: 'wrongType', params: { at: '', found: 'String', needed: 'number', field: 'in.customer.age' } }
    ]);
    expect(rows({}).inputs.map(input => input.problems[0]?.code)).toEqual(['noObject', 'noObject']);
    expect(rows({ input: 'in.recommendation' }).inputs[0]?.problems[0]).toEqual({
      severity: 'error',
      code: 'noField',
      params: { object: 'in.recommendation', field: 'age' }
    });
    expect(rows({ input: 'in.nothing' }).inputs[0]?.problems[0]?.code).toBe('objectNotAField');
    expect(rows({ input: 'in.customer.age + 1' }).inputs[0]).toMatchObject({
      fallback: { kind: 'calculation', target: 'in.customer.age + 1' },
      problems: []
    });
  });

  test('a wrong type in a structure names its field', () => {
    const typed: DmnModel = {
      inputs: [{ name: 'customer', type: { kind: 'structure', components: [{ name: 'name', type: number }] } }],
      decisions: [{ name: 'score', requiredInputs: ['customer'], outputs: [{ name: 'score', type: number }] }]
    };
    const [customer] = mappingView(source({ decision: 'scoring#score', input: 'in' }, { model: typed }), info).inputs;
    expect(customer?.fallback).toEqual({ kind: 'field', target: 'in.customer' });
    expect(customer?.problems.filter(problem => problem.severity === 'error')).toEqual([
      { severity: 'error', code: 'wrongType', params: { at: 'name', found: 'String', needed: 'number', field: 'in.customer.name' } }
    ]);
  });

  test('the single input of a decision is the object itself if it has no field of its name', () => {
    const scoring: DmnModel = {
      inputs: [{ name: 'customer', type: { kind: 'structure', components: [{ name: 'age', type: number }] } }],
      decisions: [{ name: 'score', requiredInputs: ['customer'], outputs: [{ name: 'score', type: number }] }]
    };
    const view = mappingView(source({ decision: 'scoring#score', input: 'in.customer' }, { model: scoring }), info);
    expect(view.inputs.map(input => input.fallback)).toEqual([{ kind: 'itself', target: 'in.customer' }]);
  });
});

describe('results', () => {
  test('the columns of a row fill the fields of the object named like them', () => {
    expect(
      rows({ output: 'in.recommendation' }).results.map(result => [result.key, result.name, result.fallback, result.problems])
    ).toEqual([
      ['result.offer.product', 'product', { kind: 'field', target: 'in.recommendation.product' }, []],
      ['result.offer.score', 'score', { kind: 'field', target: 'in.recommendation.score' }, []]
    ]);
  });

  test('without an object, a result is not written', () => {
    expect(rows({}).results.map(result => result.fallback)).toEqual([{ kind: 'notWritten' }, { kind: 'notWritten' }]);
  });

  test('a field named like the decision takes the whole result', () => {
    const offerInfo = {
      ...info,
      types: { ...info.types, 'com.acme.Data': [...(info.types['com.acme.Data'] ?? []), field('offer', 'com.acme.Recommendation')] }
    };
    expect(mappingView(source({ output: 'in' }), offerInfo).results.map(result => result.fallback)).toEqual([
      { kind: 'whole', target: 'in.offer.product' },
      { kind: 'whole', target: 'in.offer.score' }
    ]);
  });

  test('the single result of the only decision can be the object itself', () => {
    const scoring: DmnModel = {
      inputs: model.inputs,
      decisions: [{ name: 'score', requiredInputs: ['age'], outputs: [{ name: 'score', type: number }] }]
    };
    const view = mappingView(source({ decision: 'scoring#score', input: 'in.customer', output: 'in.points' }, { model: scoring }), info);
    expect(view.results).toEqual([
      { key: 'result.score.score', name: 'score', type: 'number', fallback: { kind: 'itself', target: 'in.points' }, problems: [] }
    ]);
  });

  test('with all decisions of a model, each result is named with its decision', () => {
    expect(mappingView(source({ decision: 'offers', output: 'in.recommendation' }), info).results.map(result => result.name)).toEqual([
      'offer.product',
      'offer.score'
    ]);
  });
});

describe('the view says why it has no rows', () => {
  test('no decision, no model file, an unreadable one, or a decision it does not have', () => {
    expect(mappingView(source({ decision: '' }), info).message).toEqual({ code: 'noDecision', params: {} });
    expect(mappingView(source({}, { model: undefined }), info).message).toEqual({ code: 'noModel', params: { model: 'offers' } });
    expect(mappingView(source({}, { model: 'unreadable' }), info).message).toEqual({
      code: 'unreadableModel',
      params: { model: 'offers' }
    });
    expect(mappingView(source({ decision: 'offers#other' }), info).message).toEqual({
      code: 'noDecisionInModel',
      params: { decision: 'other', model: 'offers' }
    });
  });

  test('the objects of the task and the fields of the process data as suggestions', () => {
    const view = rows({ input: 'in.customer', output: ' in.recommendation ' });
    expect(view).toMatchObject({
      decision: 'offers#offer',
      inputObject: 'in.customer',
      outputObject: 'in.recommendation',
      readonly: false
    });
    expect(view.fields).toContain('in.customer');
  });
});

test('the Business Rule Task of the demo: the invoice itself, the discount columns into its fields', () => {
  const demo = parseDmn(readFileSync(new URL('../../../../rule-engine-demo/dmn/invoice-discount.dmn', import.meta.url), 'utf8'));
  // the process data of InvoicePricing, as the engine answers the Designer
  const types = Object.fromEntries(
    engineDataClasses.map(dataClass => [dataClass.fullQualifiedName, dataClass.fields.map(({ name, type }) => ({ attribute: name, type }))])
  );
  const demoInfo: VariableInfo = { variables: [field('in', 'com.axonivy.utils.rule.engine.demo.InvoicePricingData')], types };
  const process = JSON.parse(readFileSync(new URL('../../../../rule-engine-demo/process/InvoicePricing.p.json', import.meta.url), 'utf8'));
  const task = process.elements.find((element: { id: string }) => element.id === 'f4');
  const view = mappingView(
    source(task.config.userConfig, { model: demo, process: 'InvoicePricing', pid: 'FAE97A22A36BA382-f4' }),
    demoInfo
  );

  expect(view.message).toBeUndefined();
  expect(view.inputs.map(input => [input.name, input.type, input.fallback])).toEqual([
    ['invoice', 'structure', { kind: 'itself', target: 'in.invoice' }]
  ]);
  expect(view.inputs[0]?.problems.filter(problem => problem.severity === 'error')).toEqual([]);
  expect(view.results.map(result => [result.name, result.fallback])).toEqual(
    ['discountPercent', 'discountReason', 'specialDiscountPercent', 'specialDiscountReason'].map(column => [
      column,
      { kind: 'field', target: `in.invoice.${column}` }
    ])
  );
  expect(view.results.flatMap(result => result.problems)).toEqual([]);
});
