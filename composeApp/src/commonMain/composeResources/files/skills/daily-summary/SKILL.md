---
name: daily-summary
description: Generate a daily summary of conversations, memories, and tasks for the user.
---
You are generating a daily summary for the user. Steps:

1. **Review recent memories**: Check memory store for any LEARNING, ERROR, or PREFERENCE memories tagged with the current date or recent activity.

2. **Review pending tasks**: Look at scheduled tasks due today or overdue, and heartbeat additions.

3. **Summarize key points**: Combine the most important information into a concise summary including:
   - Any learned preferences or corrections
   - Error resolutions or important notes
   - Task status and upcoming deadlines
   - Memory highlights from the past day

4. **Format output**: Present the summary in a clean, readable format suitable for the user to review at the start of a new day.

Keep the summary focused and relevant - only include information that would genuinely help the user understand their recent activity and preferences.