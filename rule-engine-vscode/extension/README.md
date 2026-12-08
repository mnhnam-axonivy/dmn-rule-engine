# DMN Rule Engine

DMN rules for Axon Ivy projects, next to the Axon Ivy Designer: **New DMN Rule** creates a decision table whose inputs and outputs come from the data classes of the project.

## Requirements

The Axon Ivy Designer extension (`axonivy.vscode-designer-14`): this extension adds to its menus. New DMN Rule reads the data classes that its engine compiled; the Designer runs the command of the button Rule Mapping of the mask of a DMN Rule, and the Rule Mapping view reads and saves the DMN Rule and its process data through its engine: they need a Designer that shares these with other extensions.

## New DMN Rule

**Axon Ivy > New > New DMN Rule** in the menu of a file of a project, or **Axon Ivy: New DMN Rule** in the command palette, asks for the project and a name, writes `dmn/<name>.dmn` with a default table and opens a page to choose a data class as input and one as output. **Create decision table** writes the table from their fields; **Skip** keeps the default one. The rule file opens when the page closes. The name follows the rule of the Designer for artifact ids, e.g. `member-discount`.

## Rule Mapping

The **Rule Mapping** button of the mask of a DMN Rule, i.e. a Business Rule Task, opens the **DMN Rules** view in the panel, next to its inscription, for that DMN Rule. There you choose the two objects of the DMN Rule:

- **Inputs from**: the object the inputs come from, e.g. `in.invoice`. Each input reads the field of the object with its name; a decision with one input reads the object itself if it has no such field.
- **Results to**: the object the results go to. Each result fills the field of the object with its name; without an object the results are not written.

A change goes into the DMN Rule when the field is left or Enter is pressed, as an edit in its inscription: the process editor shows it, and saving the process keeps it. The fields of the process data are suggestions. Below, the view lists the inputs and the results of the chosen decision, from the `.dmn` file of its model, each with its type and, read only, the field of its name it is mapped to, e.g. `in.invoice.discountPercent`. No field of its name, or one of another type, is an error, as the task would fail when it runs. The Designer reads and changes the DMN Rule through its engine, with its process open in the process editor: the inscription reloads after a change.

## The button of the mask

The inscription API has no button yet. Until it has, the mask declares the label `button: Rule Mapping | axonivy.dmn-rule-engine+dmnRuleEngine.showRuleMapping`, which the process editor of [mnhnam-axonivy/process-editor#2](https://github.com/mnhnam-axonivy/process-editor/pull/2) shows as a button. The Designer runs the command with `{ app, project, pid, uri }` of the element, and the DMN Rules view opens for it.

## The decision table

A DMN 1.5 file with one decision table, hit policy FIRST and a placeholder row:

- The input data class is one input data, e.g. `invoice`, with a column per value down through the data classes it contains: `invoice.customer.tier`. A list, or a data class met again, is one column.
- The output data class types the result of the decision, with a column per field. A single output field is the result itself.
- Values are texts, numbers, truth values, dates and times.
