package com.example.demo

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.ProjectManager

object CodeSelector {
    fun selectLinesInActiveFile(startLine: Int, endLine: Int) {
        ApplicationManager.getApplication().invokeLater {
            val project = ProjectManager.getInstance().openProjects.firstOrNull() ?: return@invokeLater
            val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return@invokeLater
            val document = editor.document

            val startOffset = document.getLineStartOffset(startLine)
            val endOffset = document.getLineEndOffset(endLine)

            editor.selectionModel.setSelection(startOffset, endOffset)
            editor.caretModel.moveToOffset(endOffset)

            println("Selected lines $startLine-$endLine in active file")
        }
    }
}