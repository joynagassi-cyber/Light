package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "FocusAudioEngine"
private const val SAMPLE_RATE = 22050
private const val CHUNK_SAMPLES = 2048
private const val TWO_PI = 2.0 * PI

enum class AudioCategory(val label: String) {
    ALL("Tous"),
    LOFI("Lo-Fi"),
    AMBIENT("Ambiance"),
    BINAURAL("Binaural"),
    WHITE_NOISE("Bruit Blanc")
}

enum class BinauralBand(val label: String, val carrierHz: Double, val defaultBeatHz: Double) {
    THETA("Theta · Relaxation", 180.0, 6.0),
    ALPHA("Alpha · Flow", 200.0, 10.0),
    BETA("Beta · Deep Focus", 200.0, 16.0),
    GAMMA("Gamma · Deep Work", 210.0, 40.0)
}

data class AdaptiveSoundscapeProfile(
    val intensity: Float,
    val effectiveVolume: Float,
    val binauralBand: BinauralBand,
    val binauralHz: Float,
    val binauralMixLevel: Float,
    val isDeepWorkPhase: Boolean,
    val phaseLabel: String
)

data class FocusAudioTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: AudioCategory
)

object FocusAudioCatalog {
    val tracks: List<FocusAudioTrack> = listOf(
        FocusAudioTrack(
            id = "lofi_chill",
            title = "Lo-Fi Chill 75 BPM",
            subtitle = "Rhodes doux & vinyle chaud",
            category = AudioCategory.LOFI
        ),
        FocusAudioTrack(
            id = "lofi_synth",
            title = "Lo-Fi Deep Code",
            subtitle = "Accords nocturnes & nappes douces",
            category = AudioCategory.LOFI
        ),
        FocusAudioTrack(
            id = "rain_ambient",
            title = "Pluie d'Étude",
            subtitle = "Averse apaisante & gouttes fines",
            category = AudioCategory.AMBIENT
        ),
        FocusAudioTrack(
            id = "warm_cafe",
            title = "Atelier & Feu Doux",
            subtitle = "Chaleur grave & crépitement léger",
            category = AudioCategory.AMBIENT
        ),
        FocusAudioTrack(
            id = "binaural_deep_40hz",
            title = "Binaural Deep Gamma 40 Hz",
            subtitle = "Cognition & Deep Work intense",
            category = AudioCategory.BINAURAL
        ),
        FocusAudioTrack(
            id = "binaural_beta_16hz",
            title = "Binaural Beta Flow 16 Hz",
            subtitle = "Concentration analytique soutenue",
            category = AudioCategory.BINAURAL
        ),
        FocusAudioTrack(
            id = "alpha_waves",
            title = "Ondes Alpha 10 Hz",
            subtitle = "Concentration profonde pure",
            category = AudioCategory.BINAURAL
        ),
        FocusAudioTrack(
            id = "white_noise",
            title = "Bruit Blanc Doux",
            subtitle = "Masque acoustique uniforme",
            category = AudioCategory.WHITE_NOISE
        )
    )

    fun byId(id: String?): FocusAudioTrack =
        tracks.firstOrNull { it.id == id } ?: tracks.first()

    fun isPureBinauralTrack(trackId: String): Boolean =
        trackId == "alpha_waves" || trackId == "binaural_deep_40hz" || trackId == "binaural_beta_16hz"
}

/**
 * Deterministic calculator mapping the live focus timer phase & progress to:
 * - Timer intensity (0f..1f)
 * - Adaptive output volume scaling around the user's base volume
 * - Stereo binaural beat frequency & mix depth (ramping into Beta/Gamma for deep work)
 */
object AdaptiveSoundscapeCalculator {

    fun compute(
        modeId: String,
        isRunning: Boolean,
        totalSeconds: Int,
        remainingSeconds: Int,
        elapsedSeconds: Int,
        baseVolume: Float,
        adaptiveEnabled: Boolean,
        selectedTrackId: String
    ): AdaptiveSoundscapeProfile {
        val safeBase = baseVolume.coerceIn(0f, 1f)
        val pureBinauralTrack = FocusAudioCatalog.isPureBinauralTrack(selectedTrackId)
        val trackDefaultBand = when (selectedTrackId) {
            "binaural_deep_40hz" -> BinauralBand.GAMMA
            "binaural_beta_16hz" -> BinauralBand.BETA
            else -> BinauralBand.ALPHA
        }

        if (!adaptiveEnabled) {
            return AdaptiveSoundscapeProfile(
                intensity = if (isRunning) 0.55f else 0f,
                effectiveVolume = safeBase,
                binauralBand = trackDefaultBand,
                binauralHz = trackDefaultBand.defaultBeatHz.toFloat(),
                binauralMixLevel = if (pureBinauralTrack) 1f else 0f,
                isDeepWorkPhase = modeId == "deep_code",
                phaseLabel = "Volume manuel"
            )
        }

        val safeTotal = totalSeconds.coerceAtLeast(1)
        val progress = ((safeTotal - remainingSeconds).toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)

        val intensity = when (modeId) {
            "deep_code" -> {
                if (!isRunning) {
                    0.58f
                } else {
                    when {
                        progress < 0.20f -> 0.74f + (progress / 0.20f) * 0.20f
                        progress <= 0.85f -> 0.94f + sin(((progress - 0.20f) / 0.65f) * PI).toFloat() * 0.06f
                        else -> 0.94f - ((progress - 0.85f) / 0.15f) * 0.10f
                    }.coerceIn(0.72f, 1f)
                }
            }
            "short_break" -> if (isRunning) 0.30f else 0.25f
            "stopwatch" -> {
                if (!isRunning) {
                    0.45f
                } else {
                    val ramp = (elapsedSeconds.coerceAtLeast(0) / 2700f).coerceIn(0f, 1f)
                    (0.52f + ramp * 0.44f).coerceIn(0.52f, 0.96f)
                }
            }
            else -> {
                if (!isRunning) {
                    0.45f
                } else {
                    when {
                        progress < 0.25f -> 0.56f + (progress / 0.25f) * 0.22f
                        progress <= 0.82f -> 0.78f + sin(((progress - 0.25f) / 0.57f) * PI).toFloat() * 0.08f
                        else -> 0.78f - ((progress - 0.82f) / 0.18f) * 0.10f
                    }.coerceIn(0.54f, 0.88f)
                }
            }
        }

        val isDeepWorkPhase = when (modeId) {
            "deep_code" -> true
            "stopwatch" -> elapsedSeconds >= 1200
            "pomodoro" -> isRunning && intensity >= 0.82f
            else -> false
        }

        val band: BinauralBand
        val beatHz: Float
        when (modeId) {
            "short_break" -> {
                band = BinauralBand.THETA
                beatHz = 6.0f
            }
            "deep_code" -> {
                if (intensity >= 0.84f) {
                    band = BinauralBand.GAMMA
                    beatHz = 40.0f
                } else {
                    band = BinauralBand.BETA
                    beatHz = 18.0f
                }
            }
            "stopwatch" -> {
                when {
                    elapsedSeconds >= 1800 -> {
                        band = BinauralBand.GAMMA
                        beatHz = 40.0f
                    }
                    elapsedSeconds >= 900 -> {
                        band = BinauralBand.BETA
                        beatHz = 16.0f
                    }
                    else -> {
                        band = BinauralBand.ALPHA
                        beatHz = 10.0f
                    }
                }
            }
            else -> {
                if (isDeepWorkPhase) {
                    band = BinauralBand.BETA
                    beatHz = 15.0f
                } else {
                    band = BinauralBand.ALPHA
                    beatHz = 10.0f
                }
            }
        }

        val volumeMultiplier = when {
            !isRunning -> 0.78f
            modeId == "short_break" -> 0.58f
            else -> (0.80f + intensity * 0.42f).coerceIn(0.58f, 1.22f)
        }
        val effectiveVolume = if (safeBase <= 0.01f) {
            0f
        } else {
            (safeBase * volumeMultiplier).coerceIn(0.06f, 1f)
        }

        val binauralMixLevel = when {
            pureBinauralTrack -> 1.0f
            !isRunning -> 0.0f
            modeId == "short_break" -> 0.10f
            isDeepWorkPhase -> 0.28f
            else -> 0.12f
        }

        val phaseLabel = when {
            modeId == "short_break" -> "Pause douce · Theta 6 Hz"
            !isRunning -> "En attente · Volume atténué"
            isDeepWorkPhase && band == BinauralBand.GAMMA -> "Deep Work intense · Gamma 40 Hz"
            isDeepWorkPhase -> "Deep Work · Beta ${beatHz.toInt()} Hz"
            else -> "Flow actif · Alpha ${beatHz.toInt()} Hz"
        }

        return AdaptiveSoundscapeProfile(
            intensity = intensity,
            effectiveVolume = effectiveVolume,
            binauralBand = band,
            binauralHz = beatHz,
            binauralMixLevel = binauralMixLevel,
            isDeepWorkPhase = isDeepWorkPhase,
            phaseLabel = phaseLabel
        )
    }
}

class FocusAudioEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playbackJob: Job? = null

    @Volatile
    private var targetVolume: Float = 0.65f

    @Volatile
    private var targetCarrierHz: Double = 200.0

    @Volatile
    private var targetBeatHz: Double = 10.0

    @Volatile
    private var targetBinauralMix: Float = 0f

    @Volatile
    private var currentTrackId: String = FocusAudioCatalog.tracks.first().id

    @Volatile
    private var playing: Boolean = false

    fun setVolume(volume: Float) {
        targetVolume = volume.coerceIn(0f, 1f)
    }

    fun updateAdaptiveParams(
        volume: Float,
        binauralCarrierHz: Double,
        binauralBeatHz: Double,
        binauralOverlayMix: Float
    ) {
        targetVolume = volume.coerceIn(0f, 1f)
        targetCarrierHz = binauralCarrierHz.coerceIn(110.0, 440.0)
        targetBeatHz = binauralBeatHz.coerceIn(1.0, 45.0)
        targetBinauralMix = binauralOverlayMix.coerceIn(0f, 1f)
    }

    fun start(
        trackId: String,
        volume: Float,
        binauralCarrierHz: Double = 200.0,
        binauralBeatHz: Double = 10.0,
        binauralOverlayMix: Float = if (FocusAudioCatalog.isPureBinauralTrack(trackId)) 1f else 0f
    ): Boolean {
        updateAdaptiveParams(volume, binauralCarrierHz, binauralBeatHz, binauralOverlayMix)
        if (playing && currentTrackId == trackId && playbackJob?.isActive == true) {
            return true
        }
        stop()
        currentTrackId = trackId
        playing = true
        playbackJob = scope.launch {
            runSynthesisLoop(trackId)
        }
        return true
    }

    fun stop() {
        playing = false
        playbackJob?.cancel()
        playbackJob = null
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun CoroutineScope.runSynthesisLoop(trackId: String) {
        var audioTrack: AudioTrack? = null
        try {
            val minBufBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(CHUNK_SAMPLES * 4)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                playing = false
                return
            }

            audioTrack = track
            track.play()

            val pcmBuffer = ShortArray(CHUNK_SAMPLES * 2)
            val isPureBinaural = FocusAudioCatalog.isPureBinauralTrack(trackId)
            val generator = if (isPureBinaural) null else createGenerator(trackId)

            var smoothVol = 0f
            var smoothCarrier = targetCarrierHz
            var smoothBeat = targetBeatHz
            var smoothOverlayMix = targetBinauralMix
            var leftPhase = 0.0
            var rightPhase = 0.0
            var breathSample = 0L

            while (isActive && playing) {
                val desiredVol = targetVolume
                val desiredCarrier = targetCarrierHz
                val desiredBeat = targetBeatHz
                val desiredMix = targetBinauralMix

                for (i in 0 until CHUNK_SAMPLES) {
                    smoothVol += (desiredVol - smoothVol) * 0.0025f
                    smoothCarrier += (desiredCarrier - smoothCarrier) * 0.0015
                    smoothBeat += (desiredBeat - smoothBeat) * 0.0015
                    smoothOverlayMix += (desiredMix - smoothOverlayMix) * 0.002f

                    leftPhase = (leftPhase + TWO_PI * smoothCarrier / SAMPLE_RATE) % TWO_PI
                    rightPhase = (rightPhase + TWO_PI * (smoothCarrier + smoothBeat) / SAMPLE_RATE) % TWO_PI

                    val breath = 0.88 + 0.12 * sin(TWO_PI * 0.08 * (breathSample++.toDouble() / SAMPLE_RATE))
                    val binauralL = ((sin(leftPhase) * 0.34 + sin(leftPhase * 0.5) * 0.08) * breath).toFloat()
                    val binauralR = ((sin(rightPhase) * 0.34 + sin(rightPhase * 0.5) * 0.08) * breath).toFloat()

                    val outL: Float
                    val outR: Float
                    if (isPureBinaural || generator == null) {
                        outL = binauralL
                        outR = binauralR
                    } else {
                        val base = generator.nextSample()
                        val subtleWidth = sin(breathSample.toDouble() / (SAMPLE_RATE * 3.5)).toFloat() * 0.03f
                        val baseL = base * (1f + subtleWidth)
                        val baseR = base * (1f - subtleWidth)
                        val overlay = smoothOverlayMix
                        outL = baseL * (1f - overlay * 0.25f) + binauralL * overlay
                        outR = baseR * (1f - overlay * 0.25f) + binauralR * overlay
                    }

                    val finalL = (outL * smoothVol).coerceIn(-0.98f, 0.98f)
                    val finalR = (outR * smoothVol).coerceIn(-0.98f, 0.98f)
                    pcmBuffer[i * 2] = (finalL * Short.MAX_VALUE).toInt().toShort()
                    pcmBuffer[i * 2 + 1] = (finalR * Short.MAX_VALUE).toInt().toShort()
                }
                val written = track.write(pcmBuffer, 0, pcmBuffer.size)
                if (written < 0) break
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Audio playback stopped or unavailable on this device: ${t.message}")
        } finally {
            playing = false
            runCatching {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.stop()
            }
            runCatching { audioTrack?.release() }
        }
    }

    private fun createGenerator(trackId: String): SampleGenerator = when (trackId) {
        "white_noise" -> FilteredWhiteNoiseGenerator()
        "rain_ambient" -> RainAmbientGenerator()
        "warm_cafe" -> WarmCafeGenerator()
        "lofi_synth" -> LofiSynthPadGenerator()
        else -> LofiChillBeatGenerator()
    }
}

private interface SampleGenerator {
    fun nextSample(): Float
}

private class FilteredWhiteNoiseGenerator : SampleGenerator {
    private val rng = Random(42)
    private var lp1 = 0f
    private var lp2 = 0f

    override fun nextSample(): Float {
        val raw = ((rng.nextFloat() * 2f - 1f) + (rng.nextFloat() * 2f - 1f)) * 0.5f
        lp1 += (raw - lp1) * 0.24f
        lp2 += (lp1 - lp2) * 0.24f
        return lp2 * 0.65f
    }
}

private class RainAmbientGenerator : SampleGenerator {
    private val rng = Random(108)
    private var pinkB0 = 0f
    private var pinkB1 = 0f
    private var pinkB2 = 0f
    private var dropAmp = 0f
    private var dropPhase = 0.0
    private var dropFreq = 900.0
    private var sampleIndex = 0L

    override fun nextSample(): Float {
        sampleIndex++
        val white = rng.nextFloat() * 2f - 1f
        pinkB0 = 0.997f * pinkB0 + white * 0.029f
        pinkB1 = 0.985f * pinkB1 + white * 0.032f
        pinkB2 = 0.950f * pinkB2 + white * 0.048f
        val baseRain = (pinkB0 + pinkB1 + pinkB2 + white * 0.12f) * 0.42f

        val swell = 0.85f + 0.15f * sin(TWO_PI * sampleIndex / (SAMPLE_RATE * 11.0)).toFloat()

        if (dropAmp < 0.002f && rng.nextInt(3200) == 0) {
            dropAmp = 0.12f + rng.nextFloat() * 0.12f
            dropFreq = 700.0 + rng.nextDouble() * 900.0
            dropPhase = 0.0
        }
        val drop = if (dropAmp > 0.001f) {
            dropPhase += TWO_PI * dropFreq / SAMPLE_RATE
            dropAmp *= 0.994f
            sin(dropPhase).toFloat() * dropAmp
        } else {
            0f
        }
        return (baseRain * swell + drop) * 0.85f
    }
}

private class WarmCafeGenerator : SampleGenerator {
    private val rng = Random(256)
    private var brown = 0f
    private var crackleEnv = 0f
    private var sampleIndex = 0L

    override fun nextSample(): Float {
        sampleIndex++
        val white = rng.nextFloat() * 2f - 1f
        brown = (brown + white * 0.03f).coerceIn(-1f, 1f) * 0.994f

        val t = sampleIndex.toDouble() / SAMPLE_RATE
        val warmDrone = (sin(TWO_PI * 110.0 * t) * 0.06 + sin(TWO_PI * 165.0 * t) * 0.04).toFloat()

        if (crackleEnv < 0.003f && rng.nextInt(4200) == 0) {
            crackleEnv = 0.16f + rng.nextFloat() * 0.12f
        }
        val crackle = if (crackleEnv > 0.002f) {
            crackleEnv *= 0.965f
            (rng.nextFloat() * 2f - 1f) * crackleEnv
        } else {
            0f
        }

        return (brown * 1.15f + warmDrone + crackle) * 0.75f
    }
}

private class LofiChillBeatGenerator : SampleGenerator {
    private val rng = Random(777)
    private var sampleIndex = 0L
    private var crackleLp = 0f

    private val chords = arrayOf(
        doubleArrayOf(261.63, 329.63, 392.00, 493.88, 587.33),
        doubleArrayOf(220.00, 261.63, 329.63, 392.00, 493.88),
        doubleArrayOf(174.61, 220.00, 261.63, 329.63, 392.00),
        doubleArrayOf(196.00, 246.94, 293.66, 329.63, 440.00)
    )

    override fun nextSample(): Float {
        val idx = sampleIndex++
        val t = idx.toDouble() / SAMPLE_RATE
        val beatDuration = 0.8
        val totalChordDur = beatDuration * 4.0
        val loopPos = t % (totalChordDur * chords.size)
        val chordIdx = (loopPos / totalChordDur).toInt().coerceIn(0, chords.lastIndex)
        val chordLocalT = loopPos % totalChordDur

        val wow = 1.0 + 0.0018 * sin(TWO_PI * 0.45 * t)

        val attack = (chordLocalT / 0.08).coerceIn(0.0, 1.0)
        val decay = kotlin.math.exp(-chordLocalT * 0.55)
        val chordEnv = attack * (0.35 + 0.65 * decay)

        var keys = 0.0
        val notes = chords[chordIdx]
        for (n in notes.indices) {
            val freq = notes[n] * wow
            keys += sin(TWO_PI * freq * t) * 0.10
            keys += sin(TWO_PI * (freq * 2.0) * t) * 0.022
        }

        val beatIdx = ((chordLocalT / beatDuration).toInt()) % 4
        val beatLocalT = chordLocalT % beatDuration
        var perc = 0.0
        if (beatIdx == 0 || beatIdx == 2) {
            if (beatLocalT < 0.18) {
                val kickEnv = kotlin.math.exp(-beatLocalT * 24.0)
                val kickFreq = 52.0 + 70.0 * kotlin.math.exp(-beatLocalT * 35.0)
                perc += sin(TWO_PI * kickFreq * beatLocalT) * kickEnv * 0.24
            }
        } else {
            if (beatLocalT < 0.07) {
                val brushEnv = kotlin.math.exp(-beatLocalT * 45.0)
                perc += (rng.nextFloat() * 2f - 1f) * brushEnv * 0.07
            }
        }

        val rawDust = rng.nextFloat() * 2f - 1f
        crackleLp += (rawDust - crackleLp) * 0.14f
        val vinyl = crackleLp * 0.035f

        return (keys * chordEnv + perc + vinyl).toFloat() * 0.88f
    }
}

private class LofiSynthPadGenerator : SampleGenerator {
    private val rng = Random(909)
    private var sampleIndex = 0L
    private var hissLp = 0f

    private val chords = arrayOf(
        doubleArrayOf(146.83, 220.00, 261.63, 329.63),
        doubleArrayOf(116.54, 174.61, 220.00, 293.66),
        doubleArrayOf(196.00, 233.08, 293.66, 349.23),
        doubleArrayOf(110.00, 164.81, 220.00, 293.66)
    )

    override fun nextSample(): Float {
        val idx = sampleIndex++
        val t = idx.toDouble() / SAMPLE_RATE
        val barDur = 3.6
        val loopPos = t % (barDur * chords.size)
        val chordIdx = (loopPos / barDur).toInt().coerceIn(0, chords.lastIndex)
        val localT = loopPos % barDur

        val env = (localT / 0.45).coerceIn(0.0, 1.0) *
            ((barDur - localT) / 0.45).coerceIn(0.15, 1.0)
        val drift = 1.0 + 0.002 * sin(TWO_PI * 0.3 * t)

        var pad = 0.0
        for (freq in chords[chordIdx]) {
            pad += sin(TWO_PI * freq * drift * t) * 0.13
            pad += sin(TWO_PI * (freq * 1.5) * t) * 0.03
        }

        val noise = rng.nextFloat() * 2f - 1f
        hissLp += (noise - hissLp) * 0.08f
        return (pad * env + hissLp * 0.035).toFloat()
    }
}
