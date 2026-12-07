import { readFileSync } from 'fs';
import { describe, expect, test } from 'vitest';
import engineDataClasses from '../dmn/fixtures/rule-engine-test-data-classes.json';
import { parseDmn, type DmnModel, type DmnType } from './dmn-model';
import type { VariableInfo } from './java-type-check';
import { inputKey, mappingView, outputKey, parseChoice, suggestion, toFieldName, type RuleTaskSource } from './mapping-view';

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
  });
});

describe('inputs', () => {
  test('each reads its mapping: a field that must fit, or a calculation', () => {
    const { inputs } = rows({
      'decision[offers#offer].input.age': 'in.amount + 1',
      'decision[offers#offer].input.name': 'in.customer.name'
    });
    expect(inputs).toEqual([
      { key: 'decision[offers#offer].input.age', name: 'age', type: 'number', value: 'in.amount + 1', suggestion: '', problems: [] },
      { key: 'decision[offers#offer].input.name', name: 'name', type: 'string', value: 'in.customer.name', suggestion: '', problems: [] }
    ]);
    expect(rows({ 'decision[offers#offer].input.name': 'in.points' }).inputs[1]?.problems).toEqual([
      { severity: 'error', code: 'wrongType', params: { at: '', found: 'Integer', needed: 'string' } }
    ]);
    expect(rows({ 'decision[offers#offer].input.age': 'in.customer.birthday' }).inputs[0]?.problems).toEqual([
      { severity: 'error', code: 'notAField', params: { path: 'in.customer.birthday' } }
    ]);
  });

  test('without a mapping the task fails; the field of its name is suggested', () => {
    expect(rows({}).inputs.map(input => [input.suggestion, input.problems])).toEqual([
      ['in.customer.age', [{ severity: 'error', code: 'notMapped', params: {} }]],
      ['in.customer.name', [{ severity: 'error', code: 'notMapped', params: {} }]]
    ]);
  });
});

describe('results', () => {
  test('each fills the field of its mapping', () => {
    const { results } = rows({
      'decision[offers#offer].output.product': 'in.recommendation.product',
      'decision[offers#offer].output.score': 'in.points'
    });
    expect(results.map(result => [result.key, result.name, result.value, result.problems])).toEqual([
      ['decision[offers#offer].output.product', 'product', 'in.recommendation.product', []],
      ['decision[offers#offer].output.score', 'score', 'in.points', []]
    ]);
    expect(rows({ 'decision[offers#offer].output.score': 'in.points * 2' }).results[1]?.problems[0]?.code).toBe('notAField');
  });

  test('without a mapping a result is not written: no problem, a suggestion', () => {
    expect(rows({}).results.map(result => [result.suggestion, result.problems])).toEqual([
      ['in.recommendation.product', []],
      ['in.recommendation.score', []]
    ]);
  });

  test('with all decisions of a model, each result is named with its decision', () => {
    const view = mappingView(source({ decision: 'offers' }), info);
    expect(view.results.map(result => [result.key, result.name])).toEqual([
      ['decision[offers].output.offer.product', 'offer.product'],
      ['decision[offers].output.offer.score', 'offer.score']
    ]);
  });
});

describe('suggestion', () => {
  test('the field of its name closest to in', () => {
    const nested = {
      ...info,
      types: { ...info.types, 'com.acme.Customer': [...(info.types['com.acme.Customer'] ?? []), field('amount', 'Number')] }
    };
    expect(suggestion({ name: 'amount', type: number }, nested)).toBe('in.amount');
  });

  test('in itself for a structure that fits it; nothing else', () => {
    const data: DmnType = { kind: 'structure', components: [{ name: 'amount', type: number }] };
    expect(suggestion({ name: 'data', type: data }, info)).toBe('in');
    expect(suggestion({ name: 'other', type: string }, info)).toBe('');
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

  test('the fields of the process data as suggestions, and the decision of the task', () => {
    const view = rows({});
    expect(view.fields).toContain('in.customer.age');
    expect(view).toMatchObject({ decision: 'offers#offer', readonly: false });
  });
});

describe('the Business Rule Task of the demo', () => {
  const demo = parseDmn(readFileSync(new URL('../../../../rule-engine-demo/dmn/invoice-discount.dmn', import.meta.url), 'utf8'));
  // the process data of InvoicePricing, as the engine answers the Designer
  const types = Object.fromEntries(
    engineDataClasses.map(dataClass => [dataClass.fullQualifiedName, dataClass.fields.map(({ name, type }) => ({ attribute: name, type }))])
  );
  const demoInfo: VariableInfo = { variables: [field('in', 'com.axonivy.utils.rule.engine.demo.InvoicePricingData')], types };
  const choice = 'invoice-discount#invoice_discount';
  const view = (mappings: Record<string, string>) =>
    mappingView(
      source({ decision: choice, ...mappings }, { model: demo, process: 'InvoicePricing', pid: 'FAE97A22A36BA382-f4' }),
      demoInfo
    );
  const columns = ['discountPercent', 'discountReason', 'specialDiscountPercent', 'specialDiscountReason'];

  test('unmapped: the invoice and the discount fields of the invoice are suggested', () => {
    const { inputs, results } = view({});
    expect(inputs.map(input => [input.name, input.type, input.suggestion, input.problems[0]?.code])).toEqual([
      ['invoice', 'structure', 'in.invoice', 'notMapped']
    ]);
    expect(results.map(result => [result.name, result.suggestion])).toEqual(columns.map(column => [column, `in.invoice.${column}`]));
  });

  test('mapped as its process: no problem', () => {
    const mapped = view({
      [inputKey(choice, 'invoice')]: 'in.invoice',
      ...Object.fromEntries(columns.map(column => [outputKey(choice, 'invoice_discount', column), `in.invoice.${column}`]))
    });
    expect(mapped.message).toBeUndefined();
    expect([...mapped.inputs, ...mapped.results].flatMap(row => row.problems).filter(problem => problem.severity === 'error')).toEqual([]);
  });

  test('the demo process maps every input and result', () => {
    const process = JSON.parse(
      readFileSync(new URL('../../../../rule-engine-demo/process/InvoicePricing.p.json', import.meta.url), 'utf8')
    );
    const task = process.elements.find((element: { id: string }) => element.id === 'f4');
    const { inputs, results } = view(task.config.userConfig);
    expect([...inputs, ...results].filter(row => !row.value)).toEqual([]);
  });
});
