package com.absolute.maginx.plugins

import java.io.File
import java.nio.file.Files

/**
 * Live check of the Owner Console plugins with the app's own plugin code (PluginHost + McpClient, unchanged):
 * install each published server exactly as a phone does, then Refresh it (connect + tools/list).
 * Input file: one plugin per line, "id<TAB>url<TAB>transport". Run by .github/workflows/mcp-probe.yml.
 */
fun main(args: Array<String>) {
    val lines = File(args[0]).readLines().filter { it.isNotBlank() }
    val tmp = Files.createTempDirectory("mxprobe").toFile()
    val host = PluginHost(File(tmp, "plugins"), File(tmp, "workspace"))
    var bad = 0
    for (line in lines) {
        val (id, url, transport) = line.split('\t').let { Triple(it[0], it[1], it.getOrElse(2) { "auto" }) }
        val def = host.install(PluginDef(id = "cx-$id", name = id, description = "", kind = "mcp", url = url, transport = transport, source = "featured"))
        val t0 = System.currentTimeMillis()
        try {
            val tools = host.refresh(def.id)
            println("OK    $id  ${tools.size} tools  ${System.currentTimeMillis() - t0} ms  status='${host.status[def.id]}'")
        } catch (e: Throwable) {
            bad++
            println("FAIL  $id  ${e.javaClass.simpleName}: ${e.message}  (${System.currentTimeMillis() - t0} ms)")
            e.printStackTrace(System.out)
        }
    }
    println("done: ${lines.size - bad}/${lines.size} connected")
}
