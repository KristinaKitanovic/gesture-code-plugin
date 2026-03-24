package com.example.demo

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import kotlin.concurrent.thread

object SocketServer {

    fun startServer(port: Int = 9999) {
        thread {
            val server = ServerSocket(port)
            println("Socket server started on port $port")

            while (true) {
                try {
                    val client = server.accept()
                    thread {
                        client.use { sock ->
                            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                line?.let { processMessage(it.trim()) }
                            }
                        }
                    }
                } catch (e: Exception) {
                    println("Error accepting client: ${e.message}")
                }
            }
        }
    }

    private fun processMessage(msg: String) {
        val parts = msg.split(",")
        if (parts.size == 2) {
            val startLine = parts[0].toIntOrNull() ?: return
            val endLine = parts[1].toIntOrNull() ?: return

            // selektuje linije u trenutno aktivnom fajlu
            CodeSelector.selectLinesInActiveFile(startLine, endLine)
            println("Selected lines $startLine-$endLine in active file")
        }
    }
}
