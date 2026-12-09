package com.orbin.data.deletedarchive

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSThread
import platform.posix.AF_INET
import platform.posix.SOCK_STREAM
import platform.posix.accept
import platform.posix.bind
import platform.posix.close
import platform.posix.getsockname
import platform.posix.listen
import platform.posix.recv
import platform.posix.send
import platform.posix.sockaddr_in
import platform.posix.socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Network-order port to host order. `htons`/`ntohs` are macros and are not in the iOS stubs. */
private fun hostPort(networkOrder: UShort): Int {
    val bits = networkOrder.toInt() and 0xffff
    return ((bits and 0xff) shl 8) or (bits ushr 8)
}

/**
 * The archive engine is an ephemeral session with cookies refused. A `Set-Cookie` on the first
 * response must not come back as a `Cookie` header on the next request.
 */
@OptIn(ExperimentalForeignApi::class)
class IosArchiveCookieTest {
    @Test
    fun noCookieHeaderGoesOutAfterSetCookie() =
        runTest {
            val server = Loopback()
            server.start()
            archiveHttpClient().use { client ->
                val transport = KtorArchiveTransport(client)
                val origin = "http://127.0.0.1:${server.port}/thread"
                transport.get(origin)
                transport.get(origin)
            }
            server.finish()
            val second = server.requests[1].lowercase()
            assertFalse(second.contains("cookie:"), second)
            assertTrue(second.contains("user-agent: orbin/1.0 (ios;"))
            assertFalse(second.contains("android"))
            assertEquals(IOS_AGENT, archiveUserAgent())
        }

    private class Loopback {
        var port: Int = 0
        val requests = mutableListOf<String>()
        private var fd: Int = -1

        fun start() {
            fd = socket(AF_INET, SOCK_STREAM, 0)
            memScoped {
                val address = alloc<sockaddr_in>()
                address.sin_family = AF_INET.convert()
                address.sin_port = 0u
                // 127.0.0.1 in network byte order.
                address.sin_addr.s_addr = LOOPBACK_NETWORK_ORDER
                bind(fd, address.ptr.reinterpret(), sizeOf<sockaddr_in>().toUInt())
                listen(fd, 4)
                val bound = alloc<sockaddr_in>()
                val length = alloc<kotlinx.cinterop.UIntVar>()
                length.value = sizeOf<sockaddr_in>().toUInt()
                getsockname(fd, bound.ptr.reinterpret(), length.ptr)
                port = hostPort(bound.sin_port)
            }
            NSThread.detachNewThreadWithBlock {
                repeat(2) { readOne() }
            }
        }

        fun finish() {
            if (fd >= 0) close(fd)
        }

        private fun readOne(): String {
            val client = accept(fd, null, null)
            val bytes = ByteArray(8_192)
            val count =
                bytes.usePinned { pinned ->
                    recv(client, pinned.addressOf(0), bytes.size.convert(), 0).toInt()
                }
            val text = if (count > 0) bytes.decodeToString(0, count) else ""
            requests += text
            val response =
                if (requests.size == 1) {
                    "HTTP/1.1 200 OK\r\nSet-Cookie: challenge=1; Path=/\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
                } else {
                    "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
                }
            response.encodeToByteArray().usePinned { pinned ->
                send(client, pinned.addressOf(0), response.length.convert(), 0)
            }
            close(client)
            return text
        }
    }

    private companion object {
        const val IOS_AGENT = "Orbin/1.0 (iOS; +https://github.com/defuuls/orbin)"
        const val LOOPBACK_NETWORK_ORDER: UInt = 0x0100007fu
    }
}
