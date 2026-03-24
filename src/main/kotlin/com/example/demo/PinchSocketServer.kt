package com.example.demo

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.DialogWrapper
import java.awt.Dimension
import java.awt.FlowLayout
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel
import kotlin.concurrent.thread

private enum class ResultMode { EXPLAIN, REWRITE, OTHER }

object PinchSocketServer {

    private var selectionStartOffset: Int? = null
    private var selectionEndOffset: Int? = null

    private var currentProject: Project? = null

    private var currentDialog: AIActionDialog? = null
    private var resultDialog: AIResultDialog? = null

    private var lastResultMode: ResultMode = ResultMode.OTHER
    private var pendingRewriteText: String? = null

    private var aiMenuActive = false

    fun start(port: Int = 9999) {
        thread(name = "PinchSocketServer") {
            try {
                val server = ServerSocket(port)
                println("✅ PinchSocketServer started on port $port")

                while (true) {
                    val client = server.accept()
                    thread(name = "PinchSocketClient") {
                        try {
                            client.use { sock ->
                                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                                var line: String?
                                while (reader.readLine().also { line = it } != null) {
                                    val msg = line!!.trim()
                                    if (msg.isNotEmpty()) processMessage(msg)
                                }
                            }
                        } catch (e: Exception) {
                            println("⚠ Socket client error: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                println("❌ PinchSocketServer FAILED: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    private fun processMessage(msg: String) {
        println("SOCKET MESSAGE = '$msg'")
        when {
            msg == "AI:CONFIRM" -> handleOkGesture()
            msg.startsWith("AI:CLOSE") -> handleCloseGesture()

            msg == "AI:" -> triggerAIAction()

            msg.startsWith("AI_OPTION:") -> {
                val option = msg.removePrefix("AI_OPTION:").toIntOrNull() ?: return
                ApplicationManager.getApplication().invokeLater({
                    currentDialog?.highlightOption(option)
                }, ModalityState.any())
            }

            else -> {
                if (aiMenuActive) return
                val parts = msg.split(",")
                if (parts.size == 2) {
                    val start = parts[0].toIntOrNull() ?: return
                    val end = parts[1].toIntOrNull() ?: return
                    CodeSelector.selectLinesInActiveFile(start, end)
                }
            }
        }
    }

    // OK sign: rewrite -> apply+close; explain -> close; options -> confirm
    private fun handleOkGesture() {
        ApplicationManager.getApplication().invokeLater({
            println("✅ OK gesture handler")

            // RESULT dialog prioritet
            resultDialog?.let { dlg ->
                if (dlg.window?.isShowing == true) {
                    println("✅ OK on RESULT (mode=$lastResultMode)")
                    if (lastResultMode == ResultMode.REWRITE) {
                        applyRewriteIfPending()
                    }
                    closeResultDialog()
                    return@invokeLater
                }
            }

            // OPTIONS dialog
            currentDialog?.let { dlg ->
                if (dlg.window?.isShowing == true || dlg.isVisible) {
                    println("✅ OK on OPTIONS -> confirmSelection()")
                    dlg.confirmSelection()
                    currentDialog = null
                    return@invokeLater
                }
            }

            println("ℹ️ OK ignored (no dialogs showing)")
        }, ModalityState.any())
    }

    // CLOSE gesture: ako je rewrite preview -> apply+close (što tražiš),
    // inače samo zatvori šta god je otvoreno
    private fun handleCloseGesture() {
        ApplicationManager.getApplication().invokeLater({
            println("✅ CLOSE gesture handler")

            graphDialog?.let { dlg ->
                if (dlg.isVisible) {
                    dlg.close(DialogWrapper.CANCEL_EXIT_CODE)
                    graphDialog = null
                    aiMenuActive = false
                    return@invokeLater
                }
            }

            // RESULT dialog
            resultDialog?.let { dlg ->
                if (dlg.window?.isShowing == true) {
                    println("✅ CLOSE on RESULT (mode=$lastResultMode)")
                    if (lastResultMode == ResultMode.REWRITE) {
                        applyRewriteIfPending()
                    }
                    closeResultDialog()
                    return@invokeLater
                }
            }

            // OPTIONS dialog
            currentDialog?.let { dlg ->
                if (dlg.window?.isShowing == true || dlg.isVisible) {
                    println("✅ CLOSE on OPTIONS -> closing")
                    dlg.close(DialogWrapper.CANCEL_EXIT_CODE)
                    currentDialog = null
                    aiMenuActive = false
                    return@invokeLater
                }
            }

            aiMenuActive = false
            println("ℹ️ CLOSE ignored (no dialogs showing)")
        }, ModalityState.any())
    }


    private var graphDialog: MermaidGraphDialog? = null

    private fun showMermaidDialog(mermaid: String, title: String) {
        val project = currentProject ?: return

        ApplicationManager.getApplication().invokeLater({
            graphDialog?.close(DialogWrapper.CANCEL_EXIT_CODE)
            graphDialog = null

            val dlg = MermaidGraphDialog(project, mermaid, title) {
                graphDialog = null
                aiMenuActive = false
            }

            dlg.isModal = true
            graphDialog = dlg
            dlg.show()

            dlg.window?.toFront()
            dlg.window?.requestFocus()
        }, ModalityState.any())
    }

    private fun triggerAIAction() {
        val project = ProjectManager.getInstance().openProjects.firstOrNull() ?: return
        currentProject = project

        val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return
        val selectionModel = editor.selectionModel
        val selectedText = selectionModel.selectedText ?: return

        // pamti selection za rewrite apply
        selectionStartOffset = selectionModel.selectionStart
        selectionEndOffset = selectionModel.selectionEnd

        ApplicationManager.getApplication().invokeLater({
            if (currentDialog?.window?.isShowing == true) {
                println("AI Assistant already open, ignoring trigger")
                return@invokeLater
            }

            aiMenuActive = true

            val dialog = AIActionDialog(selectedText) { choice ->
                when (choice) {
                    "AI Failure Analysis" -> {
                        lastResultMode = ResultMode.EXPLAIN
                        pendingRewriteText = null

                        ApplicationManager.getApplication().executeOnPooledThread {
                            val result = OpenAIService.analyzeFailureScenarios(selectedText)
                            ApplicationManager.getApplication().invokeLater({
                                showResultDialog(result, "AI Failure Analysis")
                            }, ModalityState.any())
                        }
                    }

                    "Rewrite" -> {
                        lastResultMode = ResultMode.REWRITE

                        ApplicationManager.getApplication().executeOnPooledThread {
                            val rewrittenRaw = OpenAIService.rewriteCode(selectedText)
                            val rewritten = sanitizeAIOutput(rewrittenRaw)
                            pendingRewriteText = rewritten

                            ApplicationManager.getApplication().invokeLater({
                                showResultDialog(
                                    rewritten,
                                    "AI Rewrite Preview (OK/CLOSE = APPLY)"
                                )
                            }, ModalityState.any())
                        }
                    }

                    "Flow Graph" -> {
                        ApplicationManager.getApplication().executeOnPooledThread {
                            val mermaid = OpenAIService.functionFlowGraph(selectedText)

                            ApplicationManager.getApplication().invokeLater({
                                showMermaidDialog(mermaid, "AI Function Flow Graph")
                            }, ModalityState.any())
                        }
                    }
                }
            }

            currentDialog = dialog
            dialog.isModal = false
            dialog.show()
        }, ModalityState.any())
    }

    private fun showResultDialog(result: String, title: String) {
        val project = currentProject ?: return

        ApplicationManager.getApplication().invokeLater({
            // zatvori stari result ako postoji
            closeResultDialog()

            val dlg = AIResultDialog(project, result, title) {
                // onClose
                resultDialog = null
                aiMenuActive = false
            }

            dlg.isModal = true
            resultDialog = dlg
            dlg.show()

            dlg.window?.toFront()
            dlg.window?.requestFocus()
        }, ModalityState.any())
    }

    private fun closeResultDialog() {
        resultDialog?.let { dlg ->
            try {
                dlg.close(DialogWrapper.CANCEL_EXIT_CODE)
            } catch (_: Throwable) {
            }
        }
        resultDialog = null
        aiMenuActive = false
    }

    private fun applyRewriteIfPending() {
        val newCode = pendingRewriteText ?: run {
            println("⚠ No pending rewrite text to apply")
            return
        }

        val project = currentProject ?: run {
            println("⚠ No project")
            return
        }

        val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: run {
            println("⚠ No editor")
            return
        }

        val document = editor.document
        val start = selectionStartOffset ?: run {
            println("⚠ No selectionStartOffset")
            return
        }
        val end = selectionEndOffset ?: run {
            println("⚠ No selectionEndOffset")
            return
        }

        println("✅ APPLY rewrite into document [$start..$end]")

        WriteCommandAction.runWriteCommandAction(project) {
            document.replaceString(start, end, newCode)
        }

        // posle apply obriši pending
        pendingRewriteText = null
    }

    private fun sanitizeAIOutput(raw: String): String {
        var s = raw.trim()

        // skini ```java ... ```
        if (s.startsWith("```")) {
            s = s.removePrefix("```").trimStart()
            // ukloni optional language tag na prvoj liniji
            val firstNl = s.indexOf('\n')
            if (firstNl != -1) {
                val firstLine = s.substring(0, firstNl).trim()
                if (firstLine.length <= 12 && firstLine.all { it.isLetterOrDigit() || it == '-' }) {
                    s = s.substring(firstNl + 1)
                }
            }
            if (s.endsWith("```")) s = s.dropLast(3)
        }

        return s.trim()
    }
}

// ============================================================
// ==================== RESULT DIALOG ========================
// ============================================================

class AIResultDialog(
    project: Project,
    private val result: String,
    private val dialogTitle: String,
    private val onClose: () -> Unit
) : DialogWrapper(project, true, IdeModalityType.IDE) {

    init {
        title = dialogTitle
        init()
    }

    override fun createCenterPanel(): JComponent {
        val textArea = javax.swing.JTextArea(result).apply {
            isEditable = false
            lineWrap = true
            wrapStyleWord = true
        }

        return javax.swing.JScrollPane(textArea).apply {
            preferredSize = Dimension(800, 600)
        }
    }

    override fun doOKAction() {
        super.doOKAction()
        onClose()
    }

    override fun doCancelAction() {
        super.doCancelAction()
        onClose()
    }

    override fun dispose() {
        super.dispose()
        onClose()
    }
}

// ============================================================
// =================== OPTIONS DIALOG ========================
// ============================================================

class AIActionDialog(
    private val selectedText: String,
    private val onChoice: (String) -> Unit
) : DialogWrapper(false) {

    private val labels = arrayOf("AI Failure Analysis", "Rewrite", "Flow Graph")
    private val buttons: Array<JButton>

    private var selectedOption: Int? = null

    private val highlightBorder =
        javax.swing.border.LineBorder(java.awt.Color(138, 43, 226), 3, true)
    private val normalBorder =
        javax.swing.border.LineBorder(java.awt.Color(130, 130, 130), 1, true)

    init {
        title = "AI Assistant Options"

        buttons = labels.mapIndexed { idx, text ->
            val optionNumber = idx + 1
            JButton(text).apply {
                preferredSize = Dimension(140, 38)
                isFocusable = false
                isFocusPainted = false
                border = normalBorder
                addActionListener { selectOption(optionNumber) }
            }
        }.toTypedArray()

        init()
        isOKActionEnabled = false
    }

    fun confirmSelection() {
        if (selectedOption == null) selectOption(1)
        doOKAction()
    }

    fun highlightOption(option: Int) {
        if (option !in 1..buttons.size) return
        selectOption(option)
    }

    private fun selectOption(option: Int) {
        selectedOption = option
        buttons.forEach { it.border = normalBorder }
        buttons[option - 1].border = highlightBorder
        isOKActionEnabled = true
    }

    override fun doOKAction() {
        val opt = selectedOption ?: return
        onChoice(labels[opt - 1])
        super.doOKAction()
    }

    override fun createCenterPanel(): JComponent {
        val panel = JPanel()
        panel.layout = javax.swing.BoxLayout(panel, javax.swing.BoxLayout.Y_AXIS)

        buttons.forEach {
            val wrapper = JPanel(FlowLayout(FlowLayout.CENTER, 10, 6))
            wrapper.maximumSize = Dimension(200, 50)
            wrapper.add(it)
            panel.add(wrapper)
        }
        return panel
    }
}