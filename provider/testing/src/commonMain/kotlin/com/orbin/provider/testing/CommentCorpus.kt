package com.orbin.provider.testing

/**
 * Post HTML every engine's comment parser is run against, so a change to the shared reader shows
 * up as a diff in each engine's golden output. Covers the markup engines emit, malformed markup, and
 * links that must or must not survive.
 */
object CommentCorpus {
    val inputs: List<String> =
        listOf(
            "",
            "plain text",
            "Tom &amp; Jerry &gt;&gt; 5 &#039;q&#039; &#39;r&#39; &quot;s&quot; &apos;t&apos; a&nbsp;b",
            "&amp &unknown; &#xZZ; &#99999999; &#0; &#x1F; &#x1F600; &#9;&#10;&#13;",
            "line one<br>line two<br/>three<BR />four",
            "a\nb\r\nc",
            "rule<hr>after<wbr>word",
            "<span class=\"quote\">&gt;implying</span>",
            "<span class=\"greenText\">&gt;green</span>",
            "<span class=\"heading\">Head</span> <span class=\"redText\">Red</span>",
            "<span class=\"spoiler\">hidden</span> <s>struck or spoiler</s>",
            "<strong>b1</strong><b>b2</b><em>i1</em><i>i2</i><u>u</u><strike>x</strike><del>d</del>",
            "<pre>code</pre> <code>inline</code>",
            "<blockquote>block</blockquote>",
            "<a href=\"#p123\" class=\"quotelink\">&gt;&gt;123</a>",
            "<a href=\"/g/thread/100#p200\" class=\"quotelink\">&gt;&gt;&gt;/g/200</a>",
            "<a href=\"/b/res/100.html#200\" class=\"quoteLink\">&gt;&gt;200</a>",
            "<a href=\"/g/res/100.html#q300\" class=\"quoteLink\">&gt;&gt;&gt;/g/300</a>",
            "<span class=\"deadlink\">&gt;&gt;404</span>",
            "<a class=\"quotelink\">&gt;&gt;55</a>",
            "<a href=\"javascript:alert(1)\" class=\"quotelink\">&gt;&gt;66</a>",
            "<a href=\"https://example.org/page?x=1\">https://example.org/page</a>",
            "<a href=\"http://example.org\">insecure</a>",
            "<a href='https://single.example/'>single</a>",
            "<a href=https://bare.example/x>bare</a>",
            "<a href=\"/tech/\">&gt;&gt;&gt;/tech/</a>",
            "<a href=\"/tech/res/1.html\">thread</a>",
            "<a href=\"#bottom\">jump</a>",
            "<a href=\"./res/1.html\">dot relative</a>",
            "<a href=\"?page=2\">query relative</a>",
            "<a href=\"res/1.html\">bare relative</a>",
            "<a href=\"//evil.example/x\">protocol relative</a>",
            "<a href=\"javascript:alert(1)\">js</a>",
            "<a href=\" JaVaScRiPt:alert(1)\">js mixed</a>",
            "<a href=\"data:text/html,x\">data</a>",
            "<a href=\"intent://x\">intent</a>",
            "<a href=\"mailto:a@b.example\">mail</a>",
            "<a href=\"ftp://files.example/x\">ftp</a>",
            "<a href=\"https://exa mple.org\">space</a>",
            "<a href=\"\">empty</a>",
            "<a>no href</a>",
            "<font color=red>red</font> <div class=\"x\">div</div>",
            "</span>stray close<span>unclosed",
            "a < b and c > d",
            "<span class=\"quote\"",
            "<span title=\"class=quote\" class=\"spoiler\">attr order</span>",
            "<span data-class=\"quote\">not a class</span>",
            "<b><i><u>nested</u></i></b>",
            "<span class=\"quote\"><a href=\"#p1\" class=\"quotelink\">&gt;&gt;1</a> text</span>",
            "<a href=\"https://example.org/&amp;x\">entity in href</a>",
            "<b>" + "<i>".repeat(40) + "deep" + "</i>".repeat(40) + "</b>",
        )
}
