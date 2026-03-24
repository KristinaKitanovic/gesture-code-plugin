package com.example.demo

import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.project.Project


class PluginStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        // Pokreće server odmah po startu IDE-a
        PinchSocketServer.start()
        println("PinchSocketServer started")
    }
}
