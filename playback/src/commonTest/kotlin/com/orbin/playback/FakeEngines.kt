package com.orbin.playback

/** A player that records what the core asked of it, and lets a test speak for it. */
class FakeEngine(
    val source: String,
    val requestsAudioFocus: Boolean,
    private val reportTo: (EngineReport) -> Unit,
) : PlayerEngine {
    val calls = mutableListOf<String>()
    var volume: Float? = null
        private set
    var speed: Float? = null
        private set
    var loop: Boolean? = null
        private set
    var released = false

    override fun open(
        fromMs: Long,
        paused: Boolean,
    ) {
        calls += "open($fromMs, paused=$paused)"
    }

    override fun play() {
        calls += "play"
    }

    override fun pause() {
        calls += "pause"
    }

    override fun seekTo(ms: Long) {
        calls += "seekTo($ms)"
    }

    override fun setVolume(volume: Float) {
        this.volume = volume
    }

    override fun setSpeed(speed: Float) {
        this.speed = speed
    }

    override fun setLooping(loop: Boolean) {
        this.loop = loop
    }

    fun report(report: EngineReport) = reportTo(report)

    val opens: List<String> get() = calls.filter { it.startsWith("open") }
}

class FakeEngineHost : EngineHost<String> {
    val created = mutableListOf<FakeEngine>()
    val released = mutableListOf<FakeEngine>()
    val serverRetryCancels = mutableListOf<String>()

    /** Players alive right now: created and not yet released. */
    val live: List<FakeEngine> get() = created.filterNot { it.released }

    fun latest(source: String): FakeEngine = created.last { it.source == source }

    override fun create(
        source: String,
        requestsAudioFocus: Boolean,
        report: (EngineReport) -> Unit,
    ): PlayerEngine = FakeEngine(source, requestsAudioFocus, report).also { created += it }

    override fun release(engine: PlayerEngine) {
        val fake = engine as FakeEngine
        check(!fake.released) { "released twice: ${fake.source}" }
        fake.released = true
        released += fake
    }

    override fun cancelServerRetries(source: String) {
        serverRetryCancels += source
    }
}

val INLINE = Importance(audible = false, shownFraction = 1f)
val FULLSCREEN = Importance(audible = true, shownFraction = 1f)

fun silent(fraction: Float) = Importance(audible = false, shownFraction = fraction)
