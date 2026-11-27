package com.lexiviewer

/** Turns a document's HTML fields into one page. Styling and behaviour live in assets/lexi.css and lexi.js. */
object PageHtml {
    class Section(val label: String?, val html: String, val calculator: Boolean)

    fun stripTags(html: String): String =
        html.replace(Regex("<[^>]*>"), "")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
            .trim()

    private fun escape(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun scriptSafe(js: String): String = js.replace(Regex("</script", RegexOption.IGNORE_CASE), "<\\\\/script")

    fun render(title: String, css: String, scripts: List<String>, sections: List<Section>): String {
        val sb = StringBuilder(8192)
        sb.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        sb.append("<link rel=\"stylesheet\" href=\"lexi.css\">")
        if (css.isNotBlank()) sb.append("<style>").append(css.replace("</style", "<\\/style")).append("</style>")
        sb.append("<script src=\"lexi.js\"></script>")
        // Each script in its own tag, so one failing script cannot stop the others.
        for (s in scripts) sb.append("<script>").append(scriptSafe(s)).append("</script>\n")
        sb.append("</head><body>")
        sb.append("<h1 class=\"doc-title\">").append(escape(title)).append("</h1>")
        var n = 0
        for (s in sections) {
            if (s.label == null) {
                sb.append("<div class=\"").append(if (s.calculator) "calc" else "bare").append("\">")
                    .append(s.html).append("</div>\n")
            } else {
                sb.append("<div class=\"sec\" id=\"sec").append(n).append("\">")
                    .append("<div class=\"sech\" onclick=\"lexiToggle(this)\">").append(escape(s.label)).append("</div>")
                    .append("<div class=\"secb\">").append(s.html).append("</div></div>\n")
                n++
            }
        }
        sb.append("</body></html>")
        return sb.toString()
    }
}
