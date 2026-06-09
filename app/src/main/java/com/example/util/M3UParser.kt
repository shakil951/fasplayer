package com.example.util

import com.example.data.model.Channel
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

object M3UParser {

    fun parse(inputStream: InputStream, playlistId: Int): List<Channel> {
        val channels = mutableListOf<Channel>()
        val reader = BufferedReader(InputStreamReader(inputStream))
        var line: String?
        var currentMeta: Map<String, String>? = null

        try {
            while (reader.readLine().also { line = it } != null) {
                val trimmed = line?.trim() ?: continue
                if (trimmed.isEmpty() || trimmed.startsWith("#EXTM3U")) continue

                if (trimmed.startsWith("#EXTINF:")) {
                    currentMeta = parseExtInf(trimmed)
                } else if (!trimmed.startsWith("#")) {
                    val url = trimmed
                    val name = currentMeta?.get("name") ?: "Unknown Stream"
                    val logo = currentMeta?.get("logo") ?: ""
                    val group = currentMeta?.get("group") ?: ""
                    val type = currentMeta?.get("type") ?: "live"
                    val tvgId = currentMeta?.get("tvg-id") ?: ""

                    channels.add(
                        Channel(
                            playlistId = playlistId,
                            name = name,
                            logo = logo,
                            groupTitle = group,
                            url = url,
                            type = type,
                            tvgId = tvgId
                        )
                    )
                    currentMeta = null
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            reader.close()
        }
        return channels
    }

    private fun parseExtInf(line: String): Map<String, String> {
        val result = mutableMapOf<String, String>()

        // Find the comma which separates attributes from the channel name
        val commaIndex = line.lastIndexOf(',')
        var attributesPart = line
        var name = "Unknown Stream"

        if (commaIndex > 0) {
            attributesPart = line.substring(0, commaIndex)
            name = line.substring(commaIndex + 1).trim()
        }

        // Parse attributes using regex
        val logoRegex = """tvg-logo="([^"]+)"""".toRegex(RegexOption.IGNORE_CASE)
        val groupRegex = """group-title="([^"]+)"""".toRegex(RegexOption.IGNORE_CASE)
        val nameRegex = """tvg-name="([^"]+)"""".toRegex(RegexOption.IGNORE_CASE)
        val idRegex = """tvg-id="([^"]+)"""".toRegex(RegexOption.IGNORE_CASE)

        val logoMatch = logoRegex.find(attributesPart)
        val groupMatch = groupRegex.find(attributesPart)
        val nameMatch = nameRegex.find(attributesPart)
        val idMatch = idRegex.find(attributesPart)

        val logo = logoMatch?.groupValues?.get(1) ?: ""
        val group = groupMatch?.groupValues?.get(1) ?: ""
        val tvgName = nameMatch?.groupValues?.get(1) ?: ""
        val tvgId = idMatch?.groupValues?.get(1) ?: ""

        val finalName = tvgName.ifEmpty { name }
        result["name"] = finalName
        result["logo"] = logo
        result["group"] = group
        result["tvg-id"] = tvgId

        // Determine stream type: live or movie
        val cleanGroup = group.lowercase()
        val cleanName = finalName.lowercase()

        val yearRegex = """\b(19|20)\d{2}\b""".toRegex()
        val isMovie = cleanGroup.contains("movie") || 
                      cleanGroup.contains("মুভি") || 
                      cleanGroup.contains("film") || 
                      cleanGroup.contains("vod") || 
                      cleanName.contains("movie") || 
                      yearRegex.containsMatchIn(cleanName)

        result["type"] = if (isMovie) "movie" else "live"

        return result
    }
}
