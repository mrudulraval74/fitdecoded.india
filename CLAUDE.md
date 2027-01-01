# Working in this repository

## Jira and GitHub

Work is tracked in the Jira project `FIT`. Jira links a branch, commit or pull request to a task by the task number, so:

- Find the matching `FIT` task before starting. If there is none, create one.
- Pull request title: start with the task number, for example `FIT-165 Remove the test checkout`. For more than one task, list each: `FIT-375 FIT-376 Shorter setup`. Use the most specific task, not its epic.
- Commit message: include the task number.
- Branch name: include the task number when the name is yours to choose, for example `FIT-165-remove-test-checkout`.
- Name only the tasks the pull request really changes. Put related tasks in the description as plain links.
- Don't write `#done`, `#comment` or `#time` after a task number in a commit message. Jira can read these as commands.

The "Jira task check" workflow fails when a pull request title has no task number.
