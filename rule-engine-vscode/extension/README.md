# DMN Rule Engine

DMN rules for Axon Ivy projects, next to the Axon Ivy Designer: **New DMN Rule** creates a decision table whose inputs and outputs come from the data classes of the project.

## Requirements

The Axon Ivy Designer extension (`axonivy.vscode-designer-14`). It runs the commands of the buttons of the mask of a Business Rule Task, and this extension reads and saves the task and its process data through its engine: they need a Designer that shares these with other extensions.

## New DMN Rule

The **New DMN Rule** button of the mask of a Business Rule Task, or of its DMN Rules view, creates a rule for the task. It asks for a name, writes `dmn/<name>.dmn` with a default table into the project of the task, and opens a page to choose an object of the process data of the task as input, e.g. `in.invoice`, and one as output. **Create decision table** writes the table from the fields of their data classes and chooses its decision, **Inputs from** and **Results to** for the task; **Skip** keeps the default table. The rule file opens when the page closes. The name follows the rule of the Designer for artifact ids, e.g. `member-discount`.

## Rule Mapping

The **Rule Mapping** button of the mask of a Business Rule Task opens the **DMN Rules** view in the panel, next to its inscription. There you choose the two objects of the task:

- **Inputs from**: the object the inputs come from, e.g. `in.invoice`. Each input reads the field of the object with its name; a decision with one input reads the object itself if it has no such field.
- **Results to**: the object the results go to. Each result fills the field of the object with its name; without an object the results are not written.

A change is saved into the task when the field is left or Enter is pressed; the fields of the process data are suggestions. Below, the view lists the inputs and the results of the chosen decision, from the `.dmn` file of its model, each with its type and, read only, the field of its name it is mapped to, e.g. `in.invoice.discountPercent`. No field of its name, or one of another type, is an error, as the task would fail when it runs. The Designer reads and saves the task through its engine: the inscription of the task reloads after a change.

## The buttons of the mask

The inscription API has no button yet. Until it has, the mask declares a label `button: <label> | <extension id>+<command>`, e.g. `button: New DMN Rule | axonivy.dmn-rule-engine+dmnRuleEngine.newDmnRule`, which the process editor of [mnhnam-axonivy/process-editor#2](https://github.com/mnhnam-axonivy/process-editor/pull/2) shows as a button. The Designer runs the command with `{ app, project, pid, uri }` of the element and saves the values it answers into the configuration of the element:

- `dmnRuleEngine.newDmnRule`: the decision and the two objects of the new rule.
- `dmnRuleEngine.showRuleMapping`: nothing, it opens the DMN Rules view for the task.

## The decision table

A DMN 1.5 file with one decision table, hit policy FIRST and a placeholder row:

- The input data class is one input data, e.g. `invoice`, with a column per value down through the data classes it contains: `invoice.customer.tier`. A list, or a data class met again, is one column.
- The output data class types the result of the decision, with a column per field. A single output field is the result itself.
- Values are texts, numbers, truth values, dates and times.
