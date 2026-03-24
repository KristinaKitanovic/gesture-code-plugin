package com.example.demo

import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.jcef.JBCefBrowser
import java.awt.Dimension
import javax.swing.JComponent
import javax.swing.JPanel
import java.awt.BorderLayout

class MermaidGraphDialog(
    project: Project,
    private val mermaidCode: String,
    private val dialogTitle: String,
    private val onClose: () -> Unit
) : DialogWrapper(project, true, IdeModalityType.IDE) {

    private val browser = JBCefBrowser()

    init {
        title = dialogTitle
        init()
        loadMermaid(mermaidCode)
    }

    override fun createCenterPanel(): JComponent {
        val panel = JPanel(BorderLayout())
        panel.preferredSize = Dimension(900, 650)
        panel.add(browser.component, BorderLayout.CENTER)
        return panel
    }

    private fun loadMermaid(code: String) {
        // CDN je najbrži za hakaton demo.
        // Ako nema interneta na mašini, reći ću ti ispod kako da ubaciš mermaid lokalno u resources.
        val safe = escapeForJs(code)

        val html = """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8"/>
              <style>
                body { margin: 0; font-family: Arial, sans-serif; }
                #wrap { padding: 16px; }
                .mermaid { background: #ffffff; border-radius: 12px; padding: 16px; }
              </style>
              <script src="https://cdn.jsdelivr.net/npm/mermaid@10/dist/mermaid.min.js"></script>
            </head>
            <body>
              <div id="wrap">
                <div class="mermaid" id="m"></div>
              </div>

              <script>
                mermaid.initialize({ startOnLoad: false, securityLevel: 'loose' });

                const code = `$safe`;
                document.getElementById("m").textContent = code;

                mermaid.run({
                  querySelector: "#m"
                });
              </script>
            </body>
            </html>
        """.trimIndent()

        browser.loadHTML(html)
    }

    private fun escapeForJs(s: String): String {
        // escape za template string u JS: `...`
        return s
            .replace("\\", "\\\\")
            .replace("`", "\\`")
            .replace("$", "\\$")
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