import { expect, test } from 'vitest';
import { RULE_TASK_CLASS } from './mapping-view';
import { ruleElements } from './rule-task';

const rule = (id: string, name?: string | string[]) => ({ id, type: 'ProgramInterface', name, config: { javaClass: RULE_TASK_CLASS } });

const process = {
  id: '19A8D1C0FFEE00A1',
  elements: [
    { id: 'f0', type: 'RequestStart', name: 'start' },
    rule('f5', ['Business Rule Task', 'discount']),
    { id: 'f6', type: 'ProgramInterface', name: 'other program', config: { javaClass: 'com.acme.Other' } },
    rule('f7'),
    { id: 'S10', type: 'EmbeddedProcess', name: 'sub', elements: [rule('S10-f3', 'inner')] }
  ]
};

test('the DMN Rules of a process, also in an embedded sub process, named without the line of their type', () => {
  expect(ruleElements(process)).toEqual([
    { pid: '19A8D1C0FFEE00A1-f5', name: 'discount' },
    { pid: '19A8D1C0FFEE00A1-f7', name: 'f7' },
    { pid: '19A8D1C0FFEE00A1-S10-f3', name: 'inner' }
  ]);
  expect(ruleElements(undefined)).toEqual([]);
});
