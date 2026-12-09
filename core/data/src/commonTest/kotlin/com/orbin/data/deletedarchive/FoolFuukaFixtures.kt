package com.orbin.data.deletedarchive

internal fun fourplebs(): DeletedThreadArchiveCatalog =
    ShippedDeletedThreadArchiveCatalogs.all.single { it.id == "4plebs" }

internal object FoolFuukaFixtures {
    val normal =
        """
        {
          "100": {
            "op": {
              "num": 100,
              "subnum": 0,
              "op": 1,
              "timestamp": 1700000000,
              "capcode": "N",
              "name": "Anonymous",
              "title": "Daily check",
              "sticky": 0,
              "locked": 1,
              "deleted": 0,
              "comment_processed": "Hello<br />there",
              "media": {
                "media_id": 5,
                "spoiler": 0,
                "media_filename": "photo.jpg",
                "media_w": 800,
                "media_h": 600,
                "media_size": 1200,
                "preview_w": 125,
                "preview_h": 94,
                "media_link": "https://i.4pcdn.org/adv/100.jpg",
                "thumb_link": "https://i.4pcdn.org/adv/100s.jpg"
              }
            },
            "posts": [
              {
                "num": 101,
                "subnum": 0,
                "op": 0,
                "timestamp": 1700000100,
                "deleted": 0,
                "name": "Anonymous",
                "comment_processed": "<span class=\"greentext\"><a href=\"https://archive.4plebs.org/adv/thread/100/#100\" class=\"backlink op\">&gt;&gt;100</a></span><br />fine",
                "media": {
                  "media_filename": "track.png",
                  "media_link": "https://evil.example/track.png",
                  "thumb_link": "https://evil.example/track-thumb.png"
                }
              },
              {
                "num": 102,
                "subnum": 0,
                "op": 0,
                "timestamp": 1700000200,
                "deleted": 0,
                "comment_processed": "skipped file",
                "media": {
                  "media_filename": "secret.jpg",
                  "media_link": "https://i.4pcdn.org/adv/../secret.jpg",
                  "thumb_link": "https://i.4pcdn.org/adv/secret-thumb.jpg"
                }
              },
              {
                "num": 103,
                "subnum": 0,
                "op": 0,
                "timestamp": 1700000300,
                "deleted": 0,
                "comment_processed": "relative file",
                "media": {
                  "media_filename": "ok.jpg",
                  "media_link": "/adv/ok.jpg",
                  "thumb_link": "/adv/../sneak.jpg"
                }
              }
            ]
          }
        }
        """.trimIndent()

    val deleted =
        """
        {
          "200": {
            "op": {
              "num": "200",
              "subnum": "0",
              "op": "1",
              "timestamp": "1700000000",
              "name": "Anonymous",
              "title": "Kept",
              "deleted": "0",
              "comment_processed": "opening",
              "media": null
            },
            "posts": {
              "201": {
                "num": "201",
                "subnum": "0",
                "deleted": "1",
                "comment_processed": "this reply was deleted on the board",
                "media": null
              },
              "202": { "num": "202", "subnum": "0", "deleted": "1", "comment": "", "media": null },
              "203": { "num": "203", "subnum": "1", "deleted": "0", "comment_processed": "ghost", "media": null }
            }
          }
        }
        """.trimIndent()

    const val ERROR = """{"error":"Thread not found."}"""

    const val RATE_LIMITED = """{"error":"Search limit exceeded. Please wait 5 seconds before attempting again."}"""

    val challenge =
        """
        <!DOCTYPE html>
        <html>
        <head><title>Just a moment...</title></head>
        <body>
        <noscript><span id="challenge-error-text">Enable JavaScript and cookies to continue</span></noscript>
        <script>document.cookie = "cf_clearance=1";</script>
        </body>
        </html>
        """.trimIndent()

    val filteredReply =
        """
        {
          "300": {
            "op": { "num": 300, "subnum": 0, "op": 1, "timestamp": 1700000000, "comment_processed": "hello", "media": null },
            "posts": [
              { "num": 301, "subnum": 0, "op": 0, "timestamp": 1700000001, "comment_processed": "cp", "media": null },
              { "num": 302, "subnum": 0, "op": 0, "timestamp": 1700000002, "comment_processed": "still here", "media": null }
            ]
          }
        }
        """.trimIndent()

    val filteredThread =
        """
        {
          "400": {
            "op": { "num": 400, "subnum": 0, "op": 1, "timestamp": 1700000000, "comment_processed": "cp", "media": null },
            "posts": []
          }
        }
        """.trimIndent()
}
