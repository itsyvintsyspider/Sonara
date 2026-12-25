package io.github.itsyvintsyspider.sonara.engine

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import io.github.itsyvintsyspider.sonara.core.AttachState
import io.github.itsyvintsyspider.sonara.core.EffectStatus
import io.github.itsyvintsyspider.sonara.core.GLOBAL_SESSION
import io.github.itsyvintsyspider.sonara.core.Target
import io.github.itsyvintsyspider.sonara.core.ToneShape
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
    private class Attached(val target: Target, val effect: DynamicsProcessing) {
        /** What the effect is playing right now; lags the requested shape during a ramp. */
        var shape = ToneShape.FLAT
    }

    private val mutex = Mutex()
    private val attached = mutableMapOf<Int, Attached>()

    private val _statuses = MutableStateFlow<List<EffectStatus>>(emptyList())
    val statuses: StateFlow<List<EffectStatus>> = _statuses.asStateFlow()

    private val _events = MutableStateFlow<List<String>>(emptyList())
    val events: StateFlow<List<String>> = _events.asStateFlow()

    private val _controlChanges = MutableStateFlow(0)

    /** Changes when control is lost or regained; apply again to restore settings and refresh the status. */
    val controlChanges: StateFlow<Int> = _controlChanges.asStateFlow()

    /** Cancelling mid-ramp is safe: the next call continues from wherever the gains are. */
    suspend fun apply(targets: List<Target>, shape: ToneShape) = mutex.withLock {
        require(targets.size <= 1 || targets.none { it.sessionId == GLOBAL_SESSION }) {
            "Global and per-session effects must not overlap"
        }
        val leaving = attached.values.filter { it.target !in targets }
        ramp(leaving, ToneShape.FLAT)
        leaving.forEach(::release)

        attached.values.toList().forEach(::dropIfDead)
        val failures = targets.filter { it.sessionId !in attached }.mapNotNull(::attach)
        val current = attached.values.toList()
        ramp(current, shape)

        _statuses.value = (attached.values.map(::check) + failures +
            current.filter { it.target.sessionId !in attached }
                .map { EffectStatus(it.target, AttachState.FAILED, "stopped responding") })
            .sortedBy { it.target.sessionId }
    }

    suspend fun releaseAll() = mutex.withLock {
        attached.values.toList().forEach(::release)
        _statuses.value = emptyList()
    }

    private fun attach(target: Target): EffectStatus? {
        var effect: DynamicsProcessing? = null
        return try {
            effect = DynamicsProcessing(PRIORITY, target.sessionId, config())
            effect.setControlStatusListener { _, granted -> onControlChanged(target, granted) }
            val result = effect.setEnabled(true)
            check(result == AudioEffect.SUCCESS) { "enable returned $result" }
            attached[target.sessionId] = Attached(target, effect)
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

    private suspend fun ramp(items: List<Attached>, target: ToneShape) {
        val moving = items.filter { it.shape != target }.associateWith { it.shape }
        if (moving.isEmpty()) return
        for (step in 1..RAMP_STEPS) {
            moving.forEach { (item, start) ->
                if (attached[item.target.sessionId] === item) {
                    guarded(item) { write(item, start.towards(target, step / RAMP_STEPS.toFloat())) }
                }
            }
            if (step < RAMP_STEPS) delay(RAMP_STEP_MS)
        }
    }

    private fun write(item: Attached, shape: ToneShape) {
        if (shape.preampDb != item.shape.preampDb) item.effect.setInputGainAllChannelsTo(shape.preampDb)
        shape.bandGainsDb.forEachIndexed { band, gain ->
            if (gain != item.shape.bandGainsDb[band]) {
                item.effect.setPreEqBandAllChannelsTo(band, eqBand(band, gain))
            }
        }
        item.shape = shape
    }

    /** Reads the settings back, because some devices accept an effect and then ignore it. */
    private fun check(item: Attached): EffectStatus = try {
        val effect = item.effect
        val kept = effect.enabled &&
            abs(effect.getInputGainByChannelIndex(0) - item.shape.preampDb) < 0.1f &&
            item.shape.bandGainsDb.indices.all { band ->
                abs(effect.getPreEqBandByChannelIndex(0, band).gain - item.shape.bandGainsDb[band]) < 0.1f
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

    private fun onControlChanged(target: Target, granted: Boolean) {
        log("Session ${target.sessionId}: control ${if (granted) "regained" else "lost to another app"}")
        _controlChanges.update { it + 1 }
    }

    private fun config(): DynamicsProcessing.Config {
        val bands = ToneShape.BAND_EDGES_HZ.size
        val eq = DynamicsProcessing.Eq(true, true, bands)
        repeat(bands) { eq.setBand(it, eqBand(it, 0f)) }
        return DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, true, bands, false, 0, false, 0, true,
        )
            .setPreEqAllChannelsTo(eq)
            .setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1f, 0f))
            .build()
    }

    private fun eqBand(band: Int, gainDb: Float) =
        DynamicsProcessing.EqBand(true, ToneShape.BAND_EDGES_HZ[band], gainDb)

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
        private const val RAMP_STEPS = 12
        private const val RAMP_STEP_MS = 25L
        private const val MAX_EVENTS = 50

        fun isSupported(): Boolean = runCatching {
            AudioEffect.queryEffects().any { it.type == AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING }
        }.getOrDefault(false)
    }
}
