import { describe, expect, test } from 'vitest';
import { elementId, findRuleTask, RULE_TASK_CLASS } from './rule-task';

const ruleTask = (id: string, userConfig: Record<string, string>) => ({
  id,
  type: 'ProgramInterface',
  name: ['Business Rule Task', 'discount'],
  config: { javaClass: RULE_TASK_CLASS, userConfig }
});

const process = {
  id: '19A8D1C0FFEE00A1',
  elements: [
    { id: 'f0', type: 'RequestStart', name: 'start' },
    ruleTask('f5', { decision: 'discount#discount', input: 'in.order', output: ' ' }),
    { id: 'f6', type: 'ProgramInterface', name: 'other', config: { javaClass: 'com.acme.Other' } },
    { id: 'S10', type: 'EmbeddedProcess', name: 'sub', elements: [ruleTask('S10-f3', {})] }
  ]
};

describe('findRuleTask', () => {
  test('the Business Rule Task of the pid, with its decision and objects', () => {
    expect(findRuleTask(process, '19A8D1C0FFEE00A1-f5')).toEqual({
      pid: '19A8D1C0FFEE00A1-f5',
      name: 'Business Rule Task discount',
      decision: 'discount#discount',
      inputObject: 'in.order',
      outputObject: undefined
    });
  });

  test('in an embedded sub process', () => {
    expect(findRuleTask(process, '19A8D1C0FFEE00A1-S10-f3')).toMatchObject({ pid: '19A8D1C0FFEE00A1-S10-f3', decision: undefined });
  });

  test('no other element', () => {
    expect(findRuleTask(process, '19A8D1C0FFEE00A1-f0')).toBeUndefined();
    expect(findRuleTask(process, '19A8D1C0FFEE00A1-f6')).toBeUndefined();
    expect(findRuleTask(process, '19A8D1C0FFEE00A1-f99')).toBeUndefined();
    expect(findRuleTask(undefined, '19A8D1C0FFEE00A1-f5')).toBeUndefined();
  });
});

test('elementId', () => {
  expect(elementId('19A8D1C0FFEE00A1-f5')).toBe('f5');
  expect(elementId('19A8D1C0FFEE00A1-S10-f3')).toBe('S10-f3');
});
