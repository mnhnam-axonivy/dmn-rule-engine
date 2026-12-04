# DMN Rule Engine

DMN rules for Axon Ivy projects, next to the Axon Ivy Designer: **New DMN Rule** creates a decision table whose inputs and outputs come from the data classes of the project.

## Requirements

The Axon Ivy Designer extension (`axonivy.vscode-designer-14`): this extension adds to its menus. New DMN Rule reads the data classes that its engine compiled, and the Rule Mapping view follows its selection: both need a Designer that shares them with other extensions.

## New DMN Rule

**Axon Ivy > New > New DMN Rule** in the menu of a file of a project, or **Axon Ivy: New DMN Rule** in the command palette, asks for the project and a name, writes `dmn/<name>.dmn` with a default table and opens a page to choose a data class as input and one as output. **Create decision table** writes the table from their fields; **Skip** keeps the default one. The rule file opens when the page closes. The name follows the rule of the Designer for artifact ids, e.g. `member-discount`.

## Rule Mapping

Selecting a Business Rule Task in a process opens the **Rule Mapping** view in the panel: the task, its decision and the objects of its inputs and results, read from the process file. The mapping table is a mock for now. The view needs a Designer that shares its selected element with other extensions.

## The decision table

A DMN 1.5 file with one decision table, hit policy FIRST and a placeholder row:

- The input data class is one input data, e.g. `invoice`, with a column per value down through the data classes it contains: `invoice.customer.tier`. A list, or a data class met again, is one column.
- The output data class types the result of the decision, with a column per field. A single output field is the result itself.
- Values are texts, numbers, truth values, dates and times.
