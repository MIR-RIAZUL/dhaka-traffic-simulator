# Standing Agent Rules — Dhaka Traffic Simulator

Read `docs/agent-rules.md` at the start of every task.

- Work on the branch the task names. Never force push, never rewrite history.
- Commit messages: plain sentence, no prefix like feat or chore. Small task: 1 commit. Medium: 2 commits. Large: 3 commits. Each commit must compile and describe only its part.
- Do not use the chrome_devtools MCP tool.
- Read only the files and line ranges you need. Do not re-read or re-summarize the whole project.
- Run test.bat at most once per task. Run the long validation suite (--validate) only when the task says so. Redirect long logs to a file under logs/ (git-ignored) and show only the last 20 lines or the summary.
- At most one screenshot per task, only when the task asks for it.
- Keep REST and WebSocket contracts backward compatible unless the task says otherwise.
- Do not invent data or sources; mark unknowns as ASSUMPTION.
- Final answer: at most 25 lines: commits (hash and message), files changed (names only), test result, and anything I must decide. No long explanations.
