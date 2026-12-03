# DMN Rule Engine for VS Code

A VS Code extension for DMN rules in Axon Ivy projects, next to the Axon Ivy Designer: **New > DMN Rule** creates a decision table whose inputs and outputs come from the data classes of the project.

It requires the Axon Ivy Designer extension (`axonivy.vscode-designer-14`) and adds to its menus.

## Development

Node.js 24 and pnpm.

| Command            | What it does                                                                         |
| ------------------ | ------------------------------------------------------------------------------------ |
| `pnpm install`     | Installs the dependencies; `@axonivy` packages come from `npmjs-registry.ivyteam.ch` |
| `pnpm run build`   | Builds the extension into `extension/dist`                                           |
| `pnpm run check`   | Type check, lint, format check, tests and the check of the texts                     |
| `pnpm run package` | Builds for production and packages `extension/dmn-rule-engine-<version>.vsix`        |

**Run Extension** in VS Code (F5) starts a window with this extension and the installed Designer.
