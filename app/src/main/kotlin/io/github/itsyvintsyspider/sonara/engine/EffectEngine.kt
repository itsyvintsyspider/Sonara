package io.github.itsyvintsyspider.sonara.engine

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.os.SystemClock
import io.github.itsyvintsyspider.sonara.core.AttachState
import io.github.itsyvintsyspider.sonara.core.Band
import io.github.itsyvintsyspider.sonara.core.DynamicsParams
import io.github.itsyvintsyspider.sonara.core.EffectParams
import io.github.itsyvintsyspider.sonara.core.EffectStatus
import io.github.itsyvintsyspider.sonara.core.GLOBAL_SESSION
import io.github.itsyvintsyspider.sonara.core.LimiterParams
import io.github.itsyvintsyspider.sonara.core.Space
import io.github.itsyvintsyspider.sonara.core.Target
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Owns every AudioEffect in the app: creation, gain ramps, failures, release and status. */
class EffectEngine {
    private class Attached(val target: Target, val effect: DynamicsProcessing, val space: SpaceEffects?) {
        /** What the effect is playing right now; lags the requested settings during a ramp. */
        var params = EffectParams.NEUTRAL

        /** Another app had control and may have changed anything, so every value must be sent again. */
        @Volatile
        var stale = false
    }

    private val mutex = Mutex()
    private val attached = mutableMapOf<Int, Attached>()

    private val _statuses = MutableStateFlow<List<EffectStatus>>(emptyList())
    val statuses: StateFlow<List<EffectStatus>> = _statuses.asStateFlow()

    private val _events = MutableStateFlow<List<String>>(emptyList())
    val events: StateFlow<List<String>> = _events.asStateFlow()

    private val _spaceReport = MutableStateFlow(SpaceReport())
    val spaceReport: StateFlow<SpaceReport> = _spaceReport.asStateFlow()

    private val _controlChanges = MutableStateFlow(0)

    /** Changes when control is lost or regained; apply again to restore settings and refresh the status. */
    val controlChanges: StateFlow<Int> = _controlChanges.asStateFlow()

    /** Cancelling mid-ramp is safe: the next call continues from wherever the gains are. */
    suspend fun apply(wanted: Map<Target, EffectParams>) = mutex.withLock {
        val targets = wanted.keys
        require(targets.size <= 1 || targets.none { it.sessionId == GLOBAL_SESSION }) {
            "Global and per-session effects must not overlap"
        }
        val leaving = attached.values.filter { it.target !in targets }
        ramp(leaving.associateWith { EffectParams.NEUTRAL })
        leaving.forEach { it.space?.apply(Space()) }
        leaving.forEach(::release)

        attached.values.toList().forEach(::dropIfDead)
        val failures = targets.filter { it.sessionId !in attached }.mapNotNull(::attach)
        val current = attached.values.toList()
        ramp(current.associateWith { wanted.getValue(it.target) })

        _statuses.value = (attached.values.map(::check) + failures +
            current.filter { it.target.sessionId !in attached }
                .map { EffectStatus(it.target, AttachState.FAILED, "stopped responding") })
            .sortedBy { it.target.sessionId }

        val reports = attached.values.toList().mapNotNull { it.space?.apply(wanted.getValue(it.target).space) }
        _spaceReport.value = SpaceReport(reports.firstNotNullOfOrNull { it.reverb }, reports.firstNotNullOfOrNull { it.widening })
    }

    suspend fun releaseAll() = mutex.withLock {
        attached.values.toList().forEach(::release)
        _statuses.value = emptyList()
        _spaceReport.value = SpaceReport()
    }

    private fun attach(target: Target): EffectStatus? {
        var effect: DynamicsProcessing? = null
        return try {
            effect = DynamicsProcessing(PRIORITY, target.sessionId, config())
            // Android allows neither of these on the whole output, only on single apps.
            val space = if (target.sessionId == GLOBAL_SESSION) null else SpaceEffects(target.sessionId, ::log)
            val item = Attached(target, effect, space)
            effect.setControlStatusListener { _, granted -> onControlChanged(item, granted) }
            val result = effect.setEnabled(true)
            check(result == AudioEffect.SUCCESS) { "enable returned $result" }
            attached[target.sessionId] = item
            log("Attached to session ${target.sessionId} using ${provider(effect)}")
            null
        } catch (e: RuntimeException) {
            effect?.release()
            log("Session ${target.sessionId} failed: ${describe(e)}")
            EffectStatus(target, AttachState.FAILED, describe(e))
        }
    }

    private fun release(item: Attached) {
        attached.remove(item.target.sessionId)
        item.space?.release()
        item.effect.setControlStatusListener(null)
        runCatching { item.effect.setEnabled(false) }
        item.effect.release()
        log("Released session ${item.target.sessionId}")
    }

    /** Runs [block]; an effect that throws is released so the next apply can recreate it. */
    private fun guarded(item: Attached, block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            // Losing control also makes setters fail, but the effect must stay to get control back.
            if (runCatching { item.effect.hasControl() }.getOrDefault(false)) {
                log("Session ${item.target.sessionId} stopped responding: ${describe(e)}")
                release(item)
            }
        }
    }

    private fun dropIfDead(item: Attached) = guarded(item) { item.effect.getInputGainByChannelIndex(0) }

    /** Timed by the clock, because sending 127 bands takes a while on some phones. */
    private suspend fun ramp(goals: Map<Attached, EffectParams>) {
        val moving = goals.filter { (item, goal) -> item.stale || item.params.copy(space = goal.space) != goal }
            .map { (item, goal) -> Triple(item, item.params, goal) }
        if (moving.isEmpty()) return
        val began = SystemClock.elapsedRealtime()
        var fraction = 0f
        while (fraction < 1f) {
            // The minimum keeps sound moving while a slider drag keeps restarting the ramp.
            fraction = ((SystemClock.elapsedRealtime() - began) / RAMP_MS)
                .coerceIn(minOf(fraction + MIN_STEP, 1f), minOf(fraction + MAX_STEP, 1f))
            moving.forEach { (item, start, goal) ->
                if (attached[item.target.sessionId] === item) {
                    guarded(item) { write(item, start.towards(goal, fraction)) }
                }
            }
            if (fraction < 1f) delay(RAMP_PAUSE_MS)
        }
    }

    private fun write(item: Attached, next: EffectParams) {
        val effect = item.effect
        if (!effect.hasControl()) {
            item.stale = true
            return
        }
        val all = item.stale
        item.stale = false
        val last = item.params
        val channels = effect.channelCount
        for (index in 0 until channels) {
            val from = last.channel(index, channels)
            val to = next.channel(index, channels)
            // Turn gain down before raising bands, and up only after lowering them.
            val gainFirst = to.gainDb < from.gainDb
            val gainChanged = all || to.gainDb != from.gainDb
            if (gainChanged && gainFirst) effect.setInputGainbyChannel(index, to.gainDb)
            to.bandsDb.forEachIndexed { band, gain ->
                if (all || gain != from.bandsDb[band]) effect.setPreEqBandByChannelIndex(index, band, eqBand(band, gain))
            }
            if (gainChanged && !gainFirst) effect.setInputGainbyChannel(index, to.gainDb)
        }
        if (all || next.limiter != last.limiter) effect.setLimiterAllChannelsTo(limiter(next.limiter))
        // Moving the bands makes Android forget the level it was compressing, so they must be idle at that moment.
        if (next.dynamics.split != last.dynamics.split) writeBands(effect, last.dynamics, last.dynamics.idle(), all)
        writeBands(effect, last.dynamics, next.dynamics, all || next.dynamics.split != last.dynamics.split)
        item.params = next
    }

    private fun writeBands(effect: DynamicsProcessing, last: DynamicsParams, next: DynamicsParams, all: Boolean) =
        next.bands.indices.forEach { band ->
            if (all || next.bands[band] != last.bands[band]) effect.setMbcBandAllChannelsTo(band, compressor(next, band))
        }

    /** Reads the settings back, because some devices accept an effect and then ignore it. */
    private fun check(item: Attached): EffectStatus = try {
        val effect = item.effect
        val channels = effect.channelCount
        val kept = effect.enabled && (0 until channels).all { index ->
            val sent = item.params.channel(index, channels)
            abs(effect.getInputGainByChannelIndex(index) - sent.gainDb) < 0.1f &&
                sent.bandsDb.indices.step(BANDS_BETWEEN_CHECKS).all { band ->
                    abs(effect.getPreEqBandByChannelIndex(index, band).gain - sent.bandsDb[band]) < 0.1f
                } &&
                item.params.dynamics.bands.withIndex().all { (band, sentBand) ->
                    abs(effect.getMbcBandByChannelIndex(index, band).postGain - sentBand.gainDb) < 0.1f
                }
        }
        val state = when {
            !effect.hasControl() -> AttachState.NO_CONTROL
            !kept -> AttachState.NOT_CONFIRMED
            else -> AttachState.ACTIVE
        }
        EffectStatus(item.target, state, "engine: ${provider(effect)}".takeIf { state == AttachState.NOT_CONFIRMED })
    } catch (e: RuntimeException) {
        EffectStatus(item.target, AttachState.FAILED, describe(e))
    }

    private fun onControlChanged(item: Attached, granted: Boolean) {
        item.stale = true
        log("Session ${item.target.sessionId}: control ${if (granted) "regained" else "lost to another app"}")
        _controlChanges.update { it + 1 }
    }

    private fun config(): DynamicsProcessing.Config {
        val neutral = EffectParams.NEUTRAL
        val eq = DynamicsProcessing.Eq(true, true, EffectParams.BAND_COUNT)
        repeat(EffectParams.BAND_COUNT) { eq.setBand(it, eqBand(it, 0f)) }
        val compressor = DynamicsProcessing.Mbc(true, true, Band.entries.size)
        repeat(Band.entries.size) { compressor.setBand(it, compressor(neutral.dynamics, it)) }
        return DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
            true, EffectParams.BAND_COUNT, true, Band.entries.size, false, 0, true,
        )
            .setPreferredFrameDuration(EffectParams.FRAME_MS)
            .setPreEqAllChannelsTo(eq)
            .setMbcAllChannelsTo(compressor)
            .setLimiterAllChannelsTo(limiter(neutral.limiter))
            .build()
    }

    private fun eqBand(band: Int, gainDb: Float) =
        DynamicsProcessing.EqBand(true, EffectParams.BAND_EDGES_HZ[band], gainDb)

    /** With the noise gate out of reach. */
    private fun compressor(dynamics: DynamicsParams, band: Int) = dynamics.bands[band].let { p ->
        DynamicsProcessing.MbcBand(
            true, dynamics.edgeHz(band), p.attackMs, p.releaseMs, p.ratio, p.thresholdDb, p.kneeDb, -200f, 1f, 0f, p.gainDb,
        )
    }

    /** All channels share link group 0, so limiting does not shift the stereo image. */
    private fun limiter(p: LimiterParams) =
        DynamicsProcessing.Limiter(true, true, 0, p.attackMs, p.releaseMs, p.ratio, p.thresholdDb, p.gainDb)

    private fun log(message: String) {
        val time = LocalTime.now().truncatedTo(ChronoUnit.SECONDS)
        _events.update { (it + "$time $message").takeLast(MAX_EVENTS) }
    }

    /**
     * Android picks the implementation by effect type, and add-on modules can register their own under
     * DynamicsProcessing's type, so what answers is not always Android's engine.
     */
    private fun provider(effect: AudioEffect) =
        runCatching { effect.descriptor.let { "${it.name} by ${it.implementor}" } }.getOrDefault("unknown engine")

    private fun describe(e: RuntimeException) = "${e.javaClass.simpleName}: ${e.message}"

    companion object {
        private const val PRIORITY = 100
        private const val RAMP_MS = 300f
        private const val RAMP_PAUSE_MS = 15L
        private const val MIN_STEP = 0.04f
        private const val MAX_STEP = 0.2f
        private const val BANDS_BETWEEN_CHECKS = 14
        private const val MAX_EVENTS = 50

        fun isSupported(): Boolean = runCatching {
            AudioEffect.queryEffects().any { it.type == AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING }
        }.getOrDefault(false)
    }
}
