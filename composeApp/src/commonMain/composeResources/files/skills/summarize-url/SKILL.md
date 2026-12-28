---
name: summarize-url
description: Fetch a URL and summarize its content in a concise format.
---
You are summarizing a URL. Steps:

1. **Get the URL**: Ask the user to provide the URL they want summarized. If omitted, ask for clarification.

2. **Fetch the content**: Use `execute_shell_command` with `curl -sL <URL>` to retrieve the page content. Handle network errors gracefully.

3. **Extract key points**: Read the fetched content and identify the main topics, arguments, or facts. Distill them into 3-5 concise bullet points.

4. **Output format**: Present the summary as exactly 3-5 markdown bullet points. Do not include extra commentary, the full text, or analysis beyond the bullet points.

Keep the summary focused on the most important information — the user wants the key takeaways, not a rewrite of the entire page.