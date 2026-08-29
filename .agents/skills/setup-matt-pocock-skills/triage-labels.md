# Triage Labels

The tracker currently has category labels but no dedicated labels for the triage state machine. Keep the workflow state in triage comments and do not invent or apply a state label without explicit approval.

## Category labels

| Label | Meaning |
| --- | --- |
| `bug` | Something is broken |
| `enhancement` | New feature or improvement |
| `documentation` | Documentation change |

Other verified labels are `question`, `help wanted`, `good first issue`, `duplicate`, `invalid`, and `wontfix`. Use them only when their existing meaning matches the outcome.

## Workflow states

| Canonical state | Tracker label | Action |
| --- | --- | --- |
| `needs-triage` | none | Record in triage notes |
| `needs-info` | none | Record the question in a comment; use `question` only when appropriate |
| `ready-for-agent` | none | Record the agent brief and state in a comment |
| `ready-for-human` | none | Record the reason and state in a comment |
| `wontfix` | `wontfix` | Apply only with explicit approval and close the item |

Do not create or change remote labels without explicit user approval.
