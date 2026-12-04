import { expect, test } from 'vitest';
import { parseDmn, typeLabel } from './dmn-model';

const dmn = `<?xml version="1.0" encoding="UTF-8"?>
<definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/" id="d" name="offers" namespace="n">
  <itemDefinition name="tCustomer"><itemComponent name="age"><typeRef>number</typeRef></itemComponent><itemComponent name="vip"><typeRef>boolean</typeRef></itemComponent></itemDefinition>
  <itemDefinition name="tTags" isCollection="true"><typeRef>string</typeRef></itemDefinition>
  <inputData id="i1" name="customer"><variable name="customer" typeRef="tCustomer"/></inputData>
  <inputData id="i2" name="tags"><variable name="tags" typeRef="tTags"/></inputData>
  <decision id="d1" name="segment">
    <variable name="segment" typeRef="string"/>
    <informationRequirement><requiredInput href="#i1"/></informationRequirement>
    <decisionTable hitPolicy="FIRST"><output name="segment" typeRef="string"/></decisionTable>
  </decision>
  <decision id="d2" name="offers">
    <informationRequirement><requiredDecision href="#d1"/></informationRequirement>
    <informationRequirement><requiredInput href="#i2"/></informationRequirement>
    <decisionTable hitPolicy="COLLECT"><output name="product" typeRef="string"/><output name="score" typeRef="number"/></decisionTable>
  </decision>
  <decision id="d3" name="offer">
    <informationRequirement><requiredInput href="#i1"/></informationRequirement>
    <decisionTable hitPolicy="UNIQUE"><output name="product" typeRef="string"/><output name="validUntil" typeRef="feel:date"/></decisionTable>
  </decision>
</definitions>`;

test('the inputs and the outputs of each decision, as rule-engine reads them', () => {
  const model = parseDmn(dmn);
  expect(model.inputs.map(input => [input.name, typeLabel(input.type)])).toEqual([
    ['customer', 'structure'],
    ['tags', 'list of string']
  ]);
  expect(
    model.decisions.map(decision => [
      decision.name,
      decision.requiredInputs,
      decision.outputs.map(output => [output.name, typeLabel(output.type)])
    ])
  ).toEqual([
    // one column: the result is named like the decision
    ['segment', ['customer'], [['segment', 'string']]],
    // every matching rule: a list of rows; the inputs of the decision it requires count too
    ['offers', ['customer', 'tags'], [['offers', 'list of structure']]],
    // one row of several columns: its entries
    [
      'offer',
      ['customer'],
      [
        ['product', 'string'],
        ['validUntil', 'date']
      ]
    ]
  ]);
});

test('no DMN file', () => {
  expect(() => parseDmn('<html/>')).toThrow('Not a DMN file');
});
