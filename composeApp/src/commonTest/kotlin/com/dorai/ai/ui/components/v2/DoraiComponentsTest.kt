package com.dorai.ai.ui.components.v2

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DoraiComponentsTest {

    @Test
    fun `tool execution states and models work as expected`() {
        val running = ToolExecutionModel(
            toolName = "fetch_url",
            argsSummary = "https://example.com",
            state = ToolExecutionState.Running,
        )
        assertEquals(ToolExecutionState.Running, running.state)

        val completed = ToolExecutionModel(
            toolName = "search",
            argsSummary = "kotlin multiplatform",
            state = ToolExecutionState.Completed,
            durationText = "1.2s",
            outputText = "results found: 5",
        )
        assertEquals(ToolExecutionState.Completed, completed.state)
        assertEquals("1.2s", completed.durationText)

        val failed = ToolExecutionModel(
            toolName = "run_shell",
            argsSummary = "cat /invalid/path",
            state = ToolExecutionState.Failed,
            errorText = "No such file or directory",
        )
        assertEquals(ToolExecutionState.Failed, failed.state)

        val pending = ToolExecutionModel(
            toolName = "edit_file",
            argsSummary = "Main.kt (line 42)",
            state = ToolExecutionState.PendingApproval,
            diffText = "- old line\n+ new line",
        )
        assertEquals(ToolExecutionState.PendingApproval, pending.state)
    }

    @Test
    fun `tool duration parsing handles ascii bengali and compound spans`() {
        assertEquals(400L, parseToolDurationMs("0.4s"))
        assertEquals(1_200L, parseToolDurationMs("1.2s"))
        assertEquals(250L, parseToolDurationMs("250ms"))
        assertEquals(65_000L, parseToolDurationMs("1m 05s"))
        assertEquals(3_720_000L, parseToolDurationMs("1h 2m"))
        assertEquals(1_000L, parseToolDurationMs("১.০s"))
        assertEquals(2_500L, parseToolDurationMs("২.৫ সে"))
        assertEquals(65_000L, parseToolDurationMs("১ মি ০৫ সে"))
        assertEquals(65_000L, parseToolDurationMs("1m05s"))
        assertNull(parseToolDurationMs(null))
        assertNull(parseToolDurationMs("   "))
        assertNull(parseToolDurationMs("unknown"))
        assertNull(parseToolDurationMs("0s"))
        assertNull(parseToolDurationMs("0.0s"))
        assertNull(parseToolDurationMs("-5s"))
        assertNull(parseToolDurationMs("+2s"))
        assertNull(parseToolDurationMs("abc 5"))
        assertNull(parseToolDurationMs("1.5.5s"))
        assertNull(parseToolDurationMs("5s extra"))
    }

    @Test
    fun `tool group duration sums known values and stays null when none are known`() {
        val tools = listOf(
            ToolExecutionModel("read_file", durationText = "0.4s"),
            ToolExecutionModel("search", durationText = "0.9s"),
            ToolExecutionModel("edit_file"),
        )
        assertEquals(1_300L, summarizeToolDurations(tools))
        assertNull(summarizeToolDurations(listOf(ToolExecutionModel("read_file"))))
        assertNull(summarizeToolDurations(emptyList()))
    }

    @Test
    fun `tool duration falls back to start and end timestamps`() {
        val tool = ToolExecutionModel("read_file", startTimeMs = 1_000L, endTimeMs = 2_400L)
        assertEquals(1_400L, toolDurationMs(tool))
        assertEquals(1_400L, summarizeToolDurations(listOf(tool)))
        assertNull(toolDurationMs(ToolExecutionModel("read_file", startTimeMs = 1_000L)))
        assertEquals(
            400L,
            toolDurationMs(
                ToolExecutionModel(
                    "read_file",
                    durationText = "0.4s",
                    startTimeMs = 1_000L,
                    endTimeMs = 2_400L,
                ),
            ),
        )
    }

    @Test
    fun `default agent modes contain 4 modes`() {
        assertEquals(4, DefaultAgentModes.size)
        val modeIds = DefaultAgentModes.map { it.id }
        assertEquals(listOf("ask", "plan", "build", "review"), modeIds)
    }

    @Test
    fun `dynamic ui model handles options and lock state`() {
        val model = DynamicUiModel(
            title = "Pick a deployment option",
            options = listOf(
                DynamicUiOption("opt1", "Cloudflare Workers", "Serverless edge runtime"),
                DynamicUiOption("opt2", "Docker Container", "Standard container deployment"),
            ),
            selectedOptionId = "opt1",
            isLocked = false,
        )
        assertEquals(2, model.options.size)
        assertEquals("opt1", model.selectedOptionId)
        assertFalse(model.isLocked)

        val locked = model.copy(isLocked = true)
        assertTrue(locked.isLocked)
    }

    @Test
    fun `timeline items preserve ordering and node types`() {
        val items = listOf(
            TimelineItemModel("1", TimelineNodeType.Task, "Initialize project", state = TimelineNodeState.Completed),
            TimelineItemModel("2", TimelineNodeType.Thinking, "Analyzing requirements", state = TimelineNodeState.Completed),
            TimelineItemModel("3", TimelineNodeType.Tool, "generate_code", state = TimelineNodeState.Running),
            TimelineItemModel("4", TimelineNodeType.Note, "Review pending", state = TimelineNodeState.Pending),
        )
        assertEquals(4, items.size)
        assertEquals(TimelineNodeType.Task, items[0].type)
        assertEquals(TimelineNodeType.Thinking, items[1].type)
        assertEquals(TimelineNodeType.Tool, items[2].type)
        assertEquals(TimelineNodeType.Note, items[3].type)
        assertEquals(TimelineNodeState.Running, items[2].state)
    }

    @Test
    fun `enter sends the composer content`() {
        assertTrue(
            shouldSendOnEnter(
                isEnter = true,
                isShiftPressed = false,
                isComposing = false,
                text = "হ্যালো",
                isStreaming = false,
            ),
        )
    }

    @Test
    fun `shift enter inserts a newline instead of sending`() {
        assertFalse(
            shouldSendOnEnter(
                isEnter = true,
                isShiftPressed = true,
                isComposing = false,
                text = "হ্যালো",
                isStreaming = false,
            ),
        )
    }

    @Test
    fun `enter does not send while an ime is composing`() {
        // A half-written Bengali word must be committed by the IME, never posted.
        assertFalse(
            shouldSendOnEnter(
                isEnter = true,
                isShiftPressed = false,
                isComposing = true,
                text = "হ্যা",
                isStreaming = false,
            ),
        )
    }

    @Test
    fun `enter does not send an empty composer or during a streaming turn`() {
        assertFalse(
            shouldSendOnEnter(
                isEnter = true,
                isShiftPressed = false,
                isComposing = false,
                text = "   ",
                isStreaming = false,
            ),
        )
        assertFalse(
            shouldSendOnEnter(
                isEnter = true,
                isShiftPressed = false,
                isComposing = false,
                text = "হ্যালো",
                isStreaming = true,
            ),
        )
    }

    @Test
    fun `other keys never send`() {
        assertFalse(
            shouldSendOnEnter(
                isEnter = false,
                isShiftPressed = false,
                isComposing = false,
                text = "হ্যালো",
                isStreaming = false,
            ),
        )
    }
}
