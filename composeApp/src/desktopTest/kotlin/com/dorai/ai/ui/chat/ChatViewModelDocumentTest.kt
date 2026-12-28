package com.dorai.ai.ui.chat

import app.cash.turbine.test
import com.dorai.ai.data.TaskScheduler
import com.dorai.ai.documents.DocumentRecord
import com.dorai.ai.documents.DocumentStatus
import com.dorai.ai.testutil.FakeDataRepository
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelDocumentTest {

    private val testDispatcher = StandardTestDispatcher()
    private val unconfinedDispatcher = UnconfinedTestDispatcher()
    private lateinit var fakeRepository: FakeDataRepository

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeDataRepository()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): ChatViewModel {
        val noOpScheduler = TaskScheduler(fakeRepository, enabled = false)
        return ChatViewModel(fakeRepository, noOpScheduler, unconfinedDispatcher)
    }

    private fun tempPlatformFile(extension: String, content: String = "hello document"): PlatformFile {
        val file = File.createTempFile("dorai-doc-", ".$extension")
        file.writeText(content)
        file.deleteOnExit()
        return PlatformFile(file)
    }

    @Test
    fun `adding a text document ingests it and shows READY`() = runTest {
        val viewModel = createViewModel()
        val document = tempPlatformFile("md", "# Notes\nhello")

        viewModel.state.test {
            skipItems(1)
            viewModel.state.value.actions.addDocument(document)
            val ready = awaitItem()
            // May see QUEUED first; drain until READY.
            var state = ready
            while (state.documents.none { it.status == DocumentStatus.READY }) state = awaitItem()
            val item = state.documents.single()
            assertEquals(DocumentStatus.READY, item.status)
            assertTrue(item.displayName.endsWith(".md"))
            assertEquals(1, fakeRepository.documents.size)
        }
    }

    @Test
    fun `unsupported document extension shows snackbar and adds nothing`() = runTest {
        val viewModel = createViewModel()
        val document = tempPlatformFile("docx", "not supported")

        viewModel.state.test {
            skipItems(1)
            viewModel.state.value.actions.addDocument(document)
            val state = awaitItem()
            assertTrue(state.documents.isEmpty())
            assertTrue(state.snackbarMessage != null)
        }
    }

    @Test
    fun `ingest failure marks the document FAILED`() = runTest {
        fakeRepository.ingestDocumentError = IllegalStateException("embedding failed")
        val viewModel = createViewModel()
        val document = tempPlatformFile("txt")

        viewModel.state.test {
            skipItems(1)
            viewModel.state.value.actions.addDocument(document)
            var state = awaitItem()
            while (state.documents.none { it.status == DocumentStatus.FAILED }) state = awaitItem()
            val item = state.documents.single()
            assertEquals(DocumentStatus.FAILED, item.status)
            assertTrue(item.error!!.contains("embedding failed"))
        }
    }

    @Test
    fun `ask includes READY documents as document ids`() = runTest {
        fakeRepository.documents = listOf(
            DocumentRecord(
                id = "doc-ready",
                displayName = "notes.md",
                mimeType = "text/markdown",
                sizeBytes = 10,
                sha256 = "a".repeat(64),
                status = DocumentStatus.READY,
                createdAt = 1_000L,
                updatedAt = 1_000L,
                lastAccessedAt = 1_000L,
            ),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.state.value.actions.ask("summarize the notes")
        advanceUntilIdle()

        assertEquals(listOf("doc-ready"), fakeRepository.lastDocumentIds)
    }

    @Test
    fun `removeDocument deletes it from state and repository`() = runTest {
        fakeRepository.documents = listOf(
            DocumentRecord(
                id = "doc-1",
                displayName = "notes.md",
                mimeType = "text/markdown",
                sizeBytes = 10,
                sha256 = "a".repeat(64),
                status = DocumentStatus.READY,
                createdAt = 1_000L,
                updatedAt = 1_000L,
                lastAccessedAt = 1_000L,
            ),
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(1, viewModel.state.first().documents.size)

        viewModel.state.value.actions.removeDocument("doc-1")
        advanceUntilIdle()

        assertTrue(viewModel.state.first().documents.isEmpty())
        assertEquals(listOf("doc-1"), fakeRepository.deleteDocumentCalls)
        assertNull(viewModel.state.first().error)
    }
}
