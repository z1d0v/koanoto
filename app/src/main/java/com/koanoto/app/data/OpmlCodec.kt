package com.koanoto.app.data

import com.koanoto.app.model.PodcastShow
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.xml.parsers.SAXParserFactory

data class OpmlFeed(
    val title: String,
    val feedUrl: String,
)

object OpmlCodec {

    fun parse(xml: String): List<OpmlFeed> {
        val feeds = mutableListOf<OpmlFeed>()
        val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newSAXParser()
        val handler = object : DefaultHandler() {
            private fun attr(attrs: Attributes, name: String): String? {
                for (i in 0 until attrs.length) {
                    if (attrs.getQName(i).equals(name, ignoreCase = true)) return attrs.getValue(i)
                }
                return null
            }

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
                val tag = (qName ?: localName).orEmpty()
                if (tag.equals("outline", ignoreCase = true)) {
                    val url = attr(attributes, "xmlUrl")
                    if (!url.isNullOrBlank()) {
                        val title = attr(attributes, "text")
                            ?: attr(attributes, "title")
                            ?: url
                        feeds.add(OpmlFeed(title = title.trim(), feedUrl = url.trim()))
                    }
                }
            }
        }
        parser.parse(InputSource(StringReader(xml.trimStart('\uFEFF'))), handler)
        return feeds.distinctBy { it.feedUrl }
    }

    fun export(shows: List<PodcastShow>, appTitle: String = "Koanoto Subscriptions"): String {
        val date = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(Date())
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<opml version=\"2.0\">\n")
        sb.append("  <head>\n")
        sb.append("    <title>${escapeXml(appTitle)}</title>\n")
        sb.append("    <dateCreated>$date</dateCreated>\n")
        sb.append("  </head>\n")
        sb.append("  <body>\n")
        for (show in shows) {
            val title = escapeXml(show.title)
            val feed = escapeXml(show.feedUrl)
            val html = if (show.websiteUrl.isNotBlank()) " htmlUrl=\"${escapeXml(show.websiteUrl)}\"" else ""
            sb.append("    <outline type=\"rss\" text=\"$title\" title=\"$title\" xmlUrl=\"$feed\"$html />\n")
        }
        sb.append("  </body>\n")
        sb.append("</opml>\n")
        return sb.toString()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
