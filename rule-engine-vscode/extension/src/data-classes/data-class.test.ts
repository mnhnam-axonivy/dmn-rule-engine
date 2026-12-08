import { expect, test } from 'vitest';
import invoicePricing from '../dmn/fixtures/invoice-pricing-process-data.json';
import ruleTest from '../dmn/fixtures/rule-test-process-data.json';
import { processDataClasses, processObjects } from './data-class';
import { dmnObjects } from './java-objects';

test('processDataClasses: every type with fields that in leads to, its field types as the engine names them', () => {
  const invoice = processDataClasses(invoicePricing).find(dataClass => dataClass.name === 'Invoice');
  expect(invoice).toMatchObject({
    fullQualifiedName: 'com.axonivy.utils.rule.engine.demo.Invoice',
    namespace: 'com.axonivy.utils.rule.engine.demo'
  });
  expect(invoice?.fields).toContainEqual({ name: 'lines', type: 'List<com.axonivy.utils.rule.engine.demo.InvoiceLine>' });
});

test('processObjects: in and the fields of a data class it leads to', () => {
  expect(processObjects(invoicePricing)).toEqual([
    { path: 'in', dataClass: 'com.axonivy.utils.rule.engine.demo.InvoicePricingData' },
    { path: 'in.invoice', dataClass: 'com.axonivy.utils.rule.engine.demo.Invoice' }
  ]);
  expect(processObjects(ruleTest).map(object => object.path)).toEqual(['in', 'in.customer', 'in.customer.address', 'in.recommendation']);
});

test('the data classes of the process data resolve into DMN objects', () => {
  const dataClasses = processDataClasses(ruleTest);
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
