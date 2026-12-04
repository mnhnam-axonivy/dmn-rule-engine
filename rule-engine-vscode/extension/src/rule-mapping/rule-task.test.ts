import { describe, expect, test } from 'vitest';
import { elementId, elementName } from './rule-task';

const process = {
  id: '19A8D1C0FFEE00A1',
  elements: [
    { id: 'f0', type: 'RequestStart', name: 'start' },
    { id: 'f5', type: 'ProgramInterface', name: ['Business Rule Task', 'discount'] },
    { id: 'f6', type: 'Script' },
    { id: 'S10', type: 'EmbeddedProcess', name: 'sub', elements: [{ id: 'S10-f3', name: 'inner' }] }
  ]
};

describe('elementName', () => {
  test('the name of the element of the pid, its lines joined', () => {
    expect(elementName(process, '19A8D1C0FFEE00A1-f5')).toBe('Business Rule Task discount');
    expect(elementName(process, '19A8D1C0FFEE00A1-f0')).toBe('start');
    expect(elementName(process, '19A8D1C0FFEE00A1-f6')).toBe('');
  });

  test('in an embedded sub process', () => {
    expect(elementName(process, '19A8D1C0FFEE00A1-S10-f3')).toBe('inner');
  });

  test('no element of another pid', () => {
    expect(elementName(process, '19A8D1C0FFEE00A1-f99')).toBeUndefined();
    expect(elementName(undefined, '19A8D1C0FFEE00A1-f5')).toBeUndefined();
  });
});

test('elementId', () => {
  expect(elementId('19A8D1C0FFEE00A1-f5')).toBe('f5');
  expect(elementId('19A8D1C0FFEE00A1-S10-f3')).toBe('S10-f3');
});
