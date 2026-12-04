import { readFileSync } from 'fs';
import { describe, expect, test } from 'vitest';
import engineDataClasses from '../dmn/fixtures/rule-engine-test-data-classes.json';
import { parseDmn, type DmnModel } from './dmn-model';
import type { VariableInfo } from './java-type-check';
import { inputKey, mappingView, outputKey, parseChoice, toFieldName, type RuleTaskSource } from './mapping-view';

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
      field('note', 'String'),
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

describe('keys, as Conf of rule-engine names them', () => {
  test('parseChoice: a decision of a model, or all of them', () => {
    expect(parseChoice('offers#offer')).toEqual({ choice: 'offers#offer', model: 'offers', decision: 'offer' });
    expect(parseChoice('offers')).toEqual({ choice: 'offers', model: 'offers' });
    expect(parseChoice(' offers#offer,offers#other')).toEqual({ choice: 'offers#offer', model: 'offers', decision: 'offer' });
    expect(parseChoice('  ')).toBeUndefined();
  });

  test('inputKey and outputKey: the decision of a result too, with all decisions of a model', () => {
    expect(inputKey('offers#offer', 'age')).toBe('decision[offers#offer].input.age');
    expect(outputKey('offers#offer', 'offer', 'score')).toBe('decision[offers#offer].output.score');
    expect(outputKey('offers', 'offer', 'score')).toBe('decision[offers].output.offer.score');
  });

  test('toFieldName: a FEEL keyword with its suffix is the field it was derived from', () => {
    expect(toFieldName('function_')).toBe('function');
    expect(toFieldName('amount_')).toBe('amount_');
    expect(toFieldName('amount')).toBe('amount');
  });
});

describe('inputs', () => {
  test('each reads the field of the object with its name', () => {
    const { inputs } = rows({ input: 'in.customer', output: 'in.recommendation' });
    expect(inputs).toEqual([
      {
        key: 'decision[offers#offer].input.age',
        name: 'age',
        type: 'number',
        value: '',
        fallback: { kind: 'field', target: 'in.customer.age' },
        problems: []
      },
      {
        key: 'decision[offers#offer].input.name',
        name: 'name',
        type: 'string',
        value: '',
        fallback: { kind: 'field', target: 'in.customer.name' },
        problems: []
      }
    ]);
  });

  test('a mapping of its own: a field that must fit, or a calculation', () => {
    const { inputs } = rows({
      input: 'in.customer',
      'decision[offers#offer].input.age': 'in.amount + 1',
      'decision[offers#offer].input.name': 'in.points'
    });
    expect(inputs[0]).toMatchObject({ value: 'in.amount + 1', fallback: { kind: 'none' }, problems: [] });
    expect(inputs[1]?.problems).toEqual([{ severity: 'error', code: 'wrongType', params: { at: '', found: 'Integer', needed: 'string' } }]);
    expect(rows({ 'decision[offers#offer].input.age': 'in.customer.birthday' }).inputs[0]?.problems).toEqual([
      { severity: 'error', code: 'notAField', params: { path: 'in.customer.birthday' } }
    ]);
  });

  test('without an object, or with an object that has no such field', () => {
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
});

describe('results', () => {
  test('the columns of a row fill the fields of the object named like them', () => {
    const { results } = rows({ input: 'in.customer', output: 'in.recommendation' });
    expect(results.map(result => [result.key, result.name, result.fallback, result.problems])).toEqual([
      ['decision[offers#offer].output.product', 'product', { kind: 'field', target: 'in.recommendation.product' }, []],
      ['decision[offers#offer].output.score', 'score', { kind: 'field', target: 'in.recommendation.score' }, []]
    ]);
  });

  test('a mapping of its own must be a field that holds it; the other columns still go by name', () => {
    const { results } = rows({ output: 'in.recommendation', 'decision[offers#offer].output.score': 'in.points' });
    expect(results[1]).toMatchObject({ value: 'in.points', fallback: { kind: 'none' }, problems: [] });
    expect(results[0]?.fallback).toEqual({ kind: 'field', target: 'in.recommendation.product' });
    expect(rows({ 'decision[offers#offer].output.score': 'in.points * 2' }).results[1]?.problems[0]?.code).toBe('notAField');
  });

  test('without an object, a result is not written', () => {
    expect(rows({}).results.map(result => result.fallback)).toEqual([{ kind: 'notWritten' }, { kind: 'notWritten' }]);
  });

  test('a field named like the decision takes the whole result', () => {
    const offerInfo = {
      ...info,
      types: { ...info.types, 'com.acme.Data': [...(info.types['com.acme.Data'] ?? []), field('offer', 'com.acme.Recommendation')] }
    };
    const { results } = mappingView(source({ output: 'in' }), offerInfo);
    expect(results.map(result => result.fallback)).toEqual([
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
    expect(view.inputs.map(input => input.fallback)).toEqual([{ kind: 'field', target: 'in.customer.age' }]);
    expect(view.results).toEqual([
      {
        key: 'decision[scoring#score].output.score',
        name: 'score',
        type: 'number',
        value: '',
        fallback: { kind: 'itself', target: 'in.points' },
        problems: []
      }
    ]);
  });

  test('with all decisions of a model, each result is named with its decision', () => {
    const view = mappingView(source({ decision: 'offers', output: 'in.recommendation' }), info);
    expect(view.results.map(result => [result.key, result.name])).toEqual([
      ['decision[offers].output.offer.product', 'offer.product'],
      ['decision[offers].output.offer.score', 'offer.score']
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

  test('the fields of the process data as suggestions, and the configuration of the task', () => {
    const view = rows({ input: 'in.customer', output: 'in.recommendation' });
    expect(view.fields).toContain('in.customer.age');
    expect(view).toMatchObject({
      decision: 'offers#offer',
      inputObject: 'in.customer',
      outputObject: 'in.recommendation',
      readonly: false
    });
  });
});

test('the Business Rule Task of the demo: the invoice itself, the discount columns into its fields', () => {
  const demo = parseDmn(readFileSync(new URL('../../../../rule-engine-demo/dmn/invoice-discount.dmn', import.meta.url), 'utf8'));
  // the process data of InvoicePricing, as the engine answers the Designer
  const types = Object.fromEntries(
    engineDataClasses.map(dataClass => [dataClass.fullQualifiedName, dataClass.fields.map(({ name, type }) => ({ attribute: name, type }))])
  );
  const demoInfo: VariableInfo = { variables: [field('in', 'com.axonivy.utils.rule.engine.demo.InvoicePricingData')], types };
  const view = mappingView(
    source(
      { decision: 'invoice-discount#invoice_discount', input: 'in.invoice', output: 'in.invoice' },
      { model: demo, name: 'Business Rule Task invoice-discount', process: 'InvoicePricing', pid: 'FAE97A22A36BA382-f4' }
    ),
    demoInfo
  );

  expect(view.message).toBeUndefined();
  expect(view.inputs.map(input => [input.name, input.type, input.fallback])).toEqual([
    ['invoice', 'structure', { kind: 'itself', target: 'in.invoice' }]
  ]);
  expect(view.inputs[0]?.problems.filter(problem => problem.severity === 'error')).toEqual([]);
  expect(view.results.map(result => [result.name, result.fallback])).toEqual([
    ['discountPercent', { kind: 'field', target: 'in.invoice.discountPercent' }],
    ['discountReason', { kind: 'field', target: 'in.invoice.discountReason' }],
    ['specialDiscountPercent', { kind: 'field', target: 'in.invoice.specialDiscountPercent' }],
    ['specialDiscountReason', { kind: 'field', target: 'in.invoice.specialDiscountReason' }]
  ]);
  expect(view.results.flatMap(result => result.problems)).toEqual([]);
});
