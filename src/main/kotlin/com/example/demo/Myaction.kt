package com.example.demo

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.Messages

class Myaction : AnAction("AI Assistant") {

    override fun actionPerformed(e: AnActionEvent) {



        // Uzmi projekat iz AnActionEvent, ili prvi otvoreni projekat ako je null
        val project = e.project ?: ProjectManager.getInstance().openProjects.firstOrNull()
        ?: run {
            println("No open project found")
            return
        }

        val apiKey = System.getenv("OPENAI_API_KEY")
        if (apiKey.isNullOrBlank()) {
            Messages.showMessageDialog(
                project,
                "API key not found! Please set OPENAI_API_KEY environment variable.",
                "Error",
                Messages.getErrorIcon()
            )
            return
        }

        // Otvori AI Assistant meni, bez zavisnosti od editora
        val options = arrayOf("Explain", "Rewrite", "Optimize")

        val choiceIndex = Messages.showChooseDialog(
            project,
            "AI Assistant Options triggered by gesture",
            "AI Assistant",
            Messages.getQuestionIcon(),
            options,
            options[0]
        )

        if (choiceIndex >= 0) {
            val choice = options[choiceIndex]
            Messages.showMessageDialog(
                project,
                "Pushed '$choice' request to AI",
                "AI Push",
                Messages.getInformationIcon()
            )

            val aiResult = "AI result for '$choice' (simulated)"
            Messages.showMessageDialog(
                project,
                aiResult,
                "AI Pull",
                Messages.getInformationIcon()
            )
        }
    }
}
