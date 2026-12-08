# PHASE_LOG

Episodic memory of architectural changes: what changed, why, and **what constraints it introduced**.
Do not reopen decisions listed here without explicit instruction.

**One decision = one file**, so parallel branches never conflict on this log.

## Reading it

The filenames are the index:

```bash
ls PHASE_LOG/ | sort -r | head -12      # most recent first
ls PHASE_LOG/ | grep -i navigation      # one area
grep -rl "SubgraphContributor" PHASE_LOG/
```

## Adding an entry

Create a new file — never edit an existing one, except to append `> **Superseded by** <file>` to an entry you
overturn. Name:

```
<YYYY-MM-DD>_<TICKET>_<kebab-case-title>.md     # with a ticket
<YYYY-MM-DD>_<kebab-case-title>.md              # without one
```

Underscores separate segments, hyphens live inside them. Keep it under ~80 characters.

```markdown
---
date: 2026-11-19
task: ABC-123          # omit when there is no ticket
title: Short statement of the decision
---

# ABC-123 — Short statement of the decision

**What changed:** …

**Why:** …

**Constraints introduced:** …

**Verified:** …        # optional
```

`**Constraints introduced:**` is what earns an entry its place. Link other entries by filename, never as
"the entry above".
