package com.example.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural zero-asset audio engine featuring dynamic combat music layers
 * (Menu/Prep, Active Wave, Horde Swarm, Boss Encounter), distinct per-weapon
 * fire textures, footsteps, headshot crit chimes, boss roars, and telegraph cues.
 * Strictly freezes musical beat progression and drops level when paused.
 */
class AudioEngine {
    private val sampleRate = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile var sfxVolume: Float = 0.85f
    @Volatile var musicVolume: Float = 0.55f
    @Volatile var isPaused: Boolean = false
    @Volatile var isAppForeground: Boolean = true
    /** 0 = Menu/Prep, 1 = Active Wave, 2 = Horde Swarm, 3 = Boss Encounter */
    @Volatile var musicState: Int = 0
    @Volatile private var ambienceRunning = false
    @Volatile private var ambienceTrack: AudioTrack? = null
    private val activeOneShots = AtomicInteger(0)
    private val maxConcurrentOneShots = 12

    private val sfxAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val sfxFmt: AudioFormat = AudioFormat.Builder()
        .setSampleRate(sampleRate)
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .build()

    fun startAmbience() {
        if (ambienceRunning) return
        ambienceRunning = true
        scope.launch {
            val bufLen = sampleRate / 10 // 100ms chunks for snappy intensity/pause response
            val buffer = ShortArray(bufLen)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val fmt = AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val track = runCatching {
                AudioTrack(
                    attrs,
                    fmt,
                    bufLen * 6,
                    AudioTrack.MODE_STREAM,
                    android.media.AudioManager.AUDIO_SESSION_ID_GENERATE
                )
            }.getOrNull()
            if (track == null) {
                ambienceRunning = false
                return@launch
            }

            ambienceTrack = track
            runCatching { track.play() }.onFailure {
                runCatching { track.release() }
                ambienceTrack = null
                ambienceRunning = false
                return@launch
            }
            var phase = 0.0
            var beatTime = 0.0
            var bassPhase = 0.0
            var hordePhase = 0.0
            var trackPlaying = true
            val bassNotes = doubleArrayOf(55.0, 55.0, 65.41, 49.0)
            val hordeNotes = doubleArrayOf(110.0, 130.81, 146.83, 123.47, 110.0, 98.0)

            while (ambienceRunning) {
                if (!isAppForeground || musicVolume <= 0.01f) {
                    if (trackPlaying) {
                        runCatching { track.pause(); track.flush() }
                        trackPlaying = false
                    }
                    delay(120L)
                    continue
                }
                if (!trackPlaying) {
                    runCatching { track.play() }
                    trackPlaying = true
                }
                val state = musicState
                val paused = isPaused
                val vol = when {
                    paused -> musicVolume * 0.10f
                    state == 3 -> musicVolume * 0.28f
                    state == 2 -> musicVolume * 0.25f
                    state == 1 -> musicVolume * 0.22f
                    else -> musicVolume * 0.16f
                }

                for (i in 0 until bufLen) {
                    val dt = 1.0 / sampleRate
                    // Base industrial facility drone
                    val drone = sin(phase * 2.0 * PI * 48.0) * 0.40 +
                        sin(phase * 2.0 * PI * 72.5) * 0.18 +
                        sin(phase * 2.0 * PI * 0.30) * 0.08 * sin(phase * 2.0 * PI * 96.0)

                    var layer = 0.0
                    if (!paused) {
                        when (state) {
                            1 -> { // Active wave: ~96 BPM tactical pulse
                                val step = ((beatTime * 1.6) % 4.0)
                                val frac = step - step.toInt()
                                val note = bassNotes[step.toInt() % bassNotes.size]
                                val env = exp(-frac * 5.2) * (frac * 45.0).coerceAtMost(1.0)
                                bassPhase = (bassPhase + dt * note) % 1.0
                                layer = sin(bassPhase * 2.0 * PI) * env * 0.34
                                // Subtle metallic tick on offbeats
                                val tickFrac = ((beatTime * 3.2) % 1.0)
                                layer += (Random.nextDouble() * 2.0 - 1.0) * exp(-tickFrac * 42.0) * 0.05
                            }
                            2 -> { // Horde event: urgent ~132 BPM tension synth + alarm pulse
                                val step = ((beatTime * 4.4) % hordeNotes.size)
                                val frac = step - step.toInt()
                                val note = hordeNotes[step.toInt() % hordeNotes.size]
                                val env = exp(-frac * 7.5) * (frac * 45.0).coerceAtMost(1.0)
                                hordePhase = (hordePhase + dt * note) % 1.0
                                val raw = sin(hordePhase * 2.0 * PI) + 0.35 * sin(hordePhase * 4.0 * PI)
                                layer = raw * env * 0.28
                                val kickFrac = (beatTime * 2.2) % 1.0
                                val kickPhase = 110.0 * kickFrac - 35.0 * kickFrac * kickFrac
                                layer += sin(2.0 * PI * kickPhase) * exp(-kickFrac * 10.0) * 0.26
                            }
                            3 -> { // Boss encounter: heavy ominous fifths + slow war drums
                                val barBeat = (beatTime * 1.85) % 4.0
                                val drumFrac = barBeat - barBeat.toInt()
                                val drumPhase = 88.0 * drumFrac - 22.5 * drumFrac * drumFrac
                                val warDrum = sin(2.0 * PI * drumPhase) * exp(-drumFrac * 6.5) * 0.42
                                val swell = 0.55 + 0.45 * sin(beatTime * 0.85)
                                val fifth = (sin(phase * 2.0 * PI * 41.2) * 0.5 + sin(phase * 2.0 * PI * 61.7) * 0.38) * swell
                                layer = warDrum + fifth * 0.35
                            }
                        }
                        beatTime += dt
                    }
                    phase += dt
                    val mixed = (drone * (if (paused) 0.7 else 0.55) + layer) * vol
                    buffer[i] = (mixed * Short.MAX_VALUE)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
                runCatching { track.write(buffer, 0, bufLen) }
            }
            runCatching {
                track.stop()
                track.release()
            }
            ambienceTrack = null
        }
    }

    fun playShot(
        heavy: Boolean = false,
        arc: Boolean = false,
        weaponId: String = "mk18",
        volumeOverride: Float? = null
    ) {
        val effVol = (volumeOverride ?: sfxVolume).coerceIn(0f, 1f)
        if (effVol <= 0.01f) return
        val dur = when (weaponId) {
            "ax50" -> 0.24f
            "m870" -> 0.19f
            "xr9" -> 0.18f
            "p226" -> 0.07f
            "p90" -> 0.065f
            else -> if (heavy) 0.17f else 0.095f
        }
        playToneBurst(dur, volumeOverride = effVol) { t ->
            when {
                arc || weaponId == "xr9" -> {
                    val env = exp((-t * 15f).toDouble()).toFloat()
                    // True integrated phase for smooth downward chirp without frequency fold-back
                    val f0 = 1180f
                    val f1 = 280f
                    val phase = (f0 * t + 0.5f * ((f1 - f0) / dur) * t * t).toDouble()
                    val harmonic = sin(2.0 * PI * phase).toFloat() * 0.65f +
                        sin(2.0 * PI * phase * 1.5).toFloat() * 0.28f
                    val spark = (Random.nextFloat() * 2f - 1f) * 0.18f
                    (harmonic + spark) * env * 0.52f
                }
                weaponId == "ax50" -> {
                    val env = exp((-t * 10.5f).toDouble()).toFloat()
                    val crack = (Random.nextFloat() * 2f - 1f) * exp((-t * 28f).toDouble()).toFloat() * 0.8f
                    val phase = (135f * t - 0.5f * (95f / dur) * t * t).toDouble()
                    val boom = sin(2.0 * PI * phase).toFloat() * 0.72f
                    (crack + boom) * env * 0.58f
                }
                weaponId == "m870" || heavy -> {
                    val env = exp((-t * 14f).toDouble()).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f) * 0.82f
                    val phase = (145f * t - 0.5f * (100f / dur) * t * t).toDouble()
                    val thump = sin(2.0 * PI * phase).toFloat() * 0.55f
                    (noise + thump) * env * 0.56f
                }
                weaponId == "p226" -> {
                    val env = exp((-t * 40f).toDouble()).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f) * 0.42f
                    val phase = (380f * t - 0.5f * (220f / dur) * t * t).toDouble()
                    val pop = sin(2.0 * PI * phase).toFloat() * 0.45f
                    (noise + pop) * env * 0.42f
                }
                weaponId == "p90" -> {
                    val env = exp((-t * 36f).toDouble()).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f) * 0.55f
                    val phase = (320f * t - 0.5f * (160f / dur) * t * t).toDouble()
                    val body = sin(2.0 * PI * phase).toFloat() * 0.45f
                    (noise + body) * env * 0.45f
                }
                else -> {
                    val env = exp((-t * 26f).toDouble()).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f) * 0.65f
                    val phase = (255f * t - 0.5f * (145f / dur) * t * t).toDouble()
                    val body = sin(2.0 * PI * phase).toFloat() * 0.5f
                    (noise + body) * env * 0.52f
                }
            }
        }
    }

    fun playFootstep(sprinting: Boolean = false) {
        if (sfxVolume <= 0.01f) return
        val dur = if (sprinting) 0.06f else 0.07f
        val gain = if (sprinting) 0.22f else 0.14f
        val basePitch = 78f + Random.nextFloat() * 14f
        playToneBurst(dur) { t ->
            val env = exp((-t * 42f).toDouble()).toFloat()
            val thud = sin(2.0 * PI * basePitch * t).toFloat() * 0.65f
            val grit = (Random.nextFloat() * 2f - 1f) * 0.35f
            (thud + grit) * env * gain
        }
    }

    fun playHitMarker() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.045f) { t ->
            val env = exp((-t * 55f).toDouble()).toFloat()
            sin(2.0 * PI * 1480.0 * t).toFloat() * env * 0.34f
        }
    }

    fun playHeadshot() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.11f) { t ->
            val env = exp((-t * 28f).toDouble()).toFloat()
            val ding = sin(2.0 * PI * 2120.0 * t).toFloat() * 0.55f +
                sin(2.0 * PI * 2840.0 * t).toFloat() * 0.35f
            val snap = if (t < 0.018f) (Random.nextFloat() * 2f - 1f) * 0.5f else 0f
            (ding + snap) * env * 0.44f
        }
    }

    fun playBossRoar() {
        if (sfxVolume <= 0.01f) return
        val dur = 0.85f
        playToneBurst(dur) { t ->
            val env = (if (t < 0.12f) t / 0.12f else exp((-(t - 0.12f) * 2.8f).toDouble()).toFloat()).coerceIn(0f, 1f)
            val phase = (112f * t - 0.5f * (48f / dur) * t * t).toDouble()
            val wobble = sin(2.0 * PI * 6.5 * t).toFloat() * 0.25f
            val body = sin(2.0 * PI * phase + wobble).toFloat() * 0.55f +
                sin(2.0 * PI * phase * 1.49).toFloat() * 0.35f
            val rasp = (Random.nextFloat() * 2f - 1f) * 0.25f
            (body + rasp) * env * 0.52f
        }
    }

    fun playTelegraphCue(abilityKind: Int) {
        if (sfxVolume <= 0.01f) return
        val dur = 0.45f
        playToneBurst(dur) { t ->
            val env = (1f - t / dur).coerceIn(0f, 1f)
            val sig = when (abilityKind) {
                2 -> sin(2.0 * PI * (240f * t + 0.5f * (420f / dur) * t * t).toDouble()).toFloat() // Charger rush whine
                1 -> sin(2.0 * PI * 620.0 * t + sin(2.0 * PI * 18.0 * t) * 1.4).toFloat() // Screamer sonic windup
                3 -> sin(2.0 * PI * 190.0 * t + sin(2.0 * PI * 10.0 * t) * 0.9).toFloat() // Toxic hiss
                else -> sin(2.0 * PI * (160f * t - 0.5f * (70f / dur) * t * t).toDouble()).toFloat() // Slam rumble
            }
            val hiss = if (abilityKind == 3) (Random.nextFloat() * 2f - 1f) * 0.28f else 0f
            (sig * 0.45f + hiss) * env * 0.4f
        }
    }

    fun playAdsClick(entering: Boolean) {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.032f) { t ->
            val freq = if (entering) 740.0 else 520.0
            sin(2.0 * PI * freq * t).toFloat() * exp(-t * 85.0).toFloat() * 0.16f
        }
    }

    fun playReload() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.14f) { t ->
            val click1 = if (t < 0.04f) sin(2.0 * PI * 520.0 * t).toFloat() * exp(-t * 45.0).toFloat() else 0f
            val click2 = if (t in 0.08f..0.13f) sin(2.0 * PI * 760.0 * t).toFloat() * exp(-(t - 0.08) * 50.0).toFloat() else 0f
            (click1 + click2) * 0.38f
        }
    }

    fun playAlertSiren() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.45f) { t ->
            val phase = 320.0 * t - (140.0 / (2.0 * PI * 5.0)) * cos(2.0 * PI * 5.0 * t)
            val env = (1f - t / 0.45f).coerceIn(0f, 1f)
            sin(2.0 * PI * phase).toFloat() * env * 0.32f
        }
    }

    fun playPickup() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.16f) { t ->
            val noteStart = if (t < 0.07f) 0f else 0.07f
            val localT = t - noteStart
            val freq = if (t < 0.07f) 660.0 else 990.0
            val attack = (localT / 0.003f).coerceIn(0f, 1f)
            val env = exp((-t * 14f).toDouble()).toFloat() * attack
            sin(2.0 * PI * freq * localT).toFloat() * env * 0.3f
        }
    }

    fun playPlayerHurt() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.15f) { t ->
            val env = exp((-t * 18f).toDouble()).toFloat()
            sin(2.0 * PI * 92.0 * t).toFloat() * env * 0.5f
        }
    }

    fun playDoorOpen() {
        if (sfxVolume <= 0.01f) return
        val dur = 0.28f
        playToneBurst(dur) { t ->
            val env = (1f - t / dur).coerceIn(0f, 1f)
            val hiss = (Random.nextFloat() * 2f - 1f) * 0.22f
            val phase = (180f * t + 0.5f * (240f / dur) * t * t).toDouble()
            val servo = sin(2.0 * PI * phase).toFloat() * 0.25f
            (hiss + servo) * env
        }
    }

    fun playUiClick() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.03f) { t ->
            sin(2.0 * PI * 920.0 * t).toFloat() * exp(-t * 75.0).toFloat() * 0.2f
        }
    }

    fun playPlasmaExplosion() {
        if (sfxVolume <= 0.01f) return
        val dur = 0.55f
        playToneBurst(dur) { t ->
            val env = exp((-t * 5.2f).toDouble()).toFloat()
            val subPhase = (120f * t + 0.5f * ((32f - 120f) / dur) * t * t).toDouble()
            val sub = sin(2.0 * PI * subPhase).toFloat() * 0.65f
            val cryoPhase = (1380f * t + 0.5f * ((220f - 1380f) / dur) * t * t).toDouble()
            val cryo = sin(2.0 * PI * cryoPhase).toFloat() * exp((-t * 14f).toDouble()).toFloat() * 0.35f
            val crackle = (Random.nextFloat() * 2f - 1f) * 0.55f
            (sub + cryo + crackle) * env * 0.58f
        }
    }

    fun playHeartbeat() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.32f) { t ->
            val b1 = if (t < 0.12f) sin(2.0 * PI * 54.0 * t).toFloat() * exp((-t * 28f).toDouble()).toFloat() else 0f
            val t2 = t - 0.16f
            val b2 = if (t2 in 0f..0.12f) sin(2.0 * PI * 48.0 * t2).toFloat() * exp((-t2 * 30f).toDouble()).toFloat() * 0.78f else 0f
            (b1 + b2) * 0.44f
        }
    }

    fun playComboChime(tier: Int) {
        if (sfxVolume <= 0.01f) return
        val baseFreq = 540.0 + tier.coerceIn(1, 6) * 110.0
        playToneBurst(0.14f) { t ->
            val env = exp((-t * 22f).toDouble()).toFloat()
            (sin(2.0 * PI * baseFreq * t).toFloat() * 0.55f +
                sin(2.0 * PI * baseFreq * 1.5 * t).toFloat() * 0.25f) * env * 0.32f
        }
    }

    fun playVictoryFanfare() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.95f) { t ->
            val noteStart = when {
                t < 0.22f -> 0f
                t < 0.44f -> 0.22f
                t < 0.66f -> 0.44f
                else -> 0.66f
            }
            val freq = when {
                t < 0.22f -> 440.0
                t < 0.44f -> 554.37
                t < 0.66f -> 659.25
                else -> 880.0
            }
            val localT = t - noteStart
            val attack = (localT / 0.004f).coerceIn(0f, 1f)
            val env = exp((-t * 2.4f).toDouble()).toFloat() * attack
            (sin(2.0 * PI * freq * localT).toFloat() * 0.55f +
                sin(2.0 * PI * (freq * 0.5) * localT).toFloat() * 0.30f) * env * 0.42f
        }
    }

    fun playDash() {
        if (sfxVolume <= 0.01f) return
        val dur = 0.18f
        playToneBurst(dur) { t ->
            val env = (1f - t / dur).coerceIn(0f, 1f) * exp((-t * 8f).toDouble()).toFloat()
            val whoosh = (Random.nextFloat() * 2f - 1f) * 0.52f
            val phase = (210f * t + 0.5f * (320f / dur) * t * t).toDouble()
            val air = sin(2.0 * PI * phase).toFloat() * 0.35f
            (whoosh + air) * env * 0.5f
        }
    }

    fun playMeleeShove() {
        if (sfxVolume <= 0.01f) return
        val dur = 0.16f
        playToneBurst(dur) { t ->
            val env = exp((-t * 18f).toDouble()).toFloat()
            val phase = (180f * t - 0.5f * (120f / dur) * t * t).toDouble()
            val thump = sin(2.0 * PI * phase).toFloat() * 0.72f
            val snap = (Random.nextFloat() * 2f - 1f) * exp((-t * 34f).toDouble()).toFloat() * 0.55f
            (thump + snap) * env * 0.56f
        }
    }

    fun playGrenadeThrow() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.11f) { t ->
            val env = exp((-t * 24f).toDouble()).toFloat()
            val pin = if (t < 0.03f) sin(2.0 * PI * 1820.0 * t).toFloat() * 0.38f else 0f
            val toss = (Random.nextFloat() * 2f - 1f) * 0.25f
            (pin + toss) * env * 0.45f
        }
    }

    fun playActiveReloadSuccess() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.18f) { t ->
            val noteStart = if (t < 0.07f) 0f else 0.07f
            val localT = t - noteStart
            val freq = if (t < 0.07f) 880.0 else 1318.5
            val attack = (localT / 0.003f).coerceIn(0f, 1f)
            val env = exp((-t * 14f).toDouble()).toFloat() * attack
            (sin(2.0 * PI * freq * localT).toFloat() * 0.55f +
                sin(2.0 * PI * (freq * 1.5) * localT).toFloat() * 0.25f) * env * 0.4f
        }
    }

    fun playOverchargePickup() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.42f) { t ->
            val noteStart = when {
                t < 0.12f -> 0f
                t < 0.24f -> 0.12f
                else -> 0.24f
            }
            val freq = when {
                t < 0.12f -> 523.25
                t < 0.24f -> 659.25
                else -> 1046.5
            }
            val localT = t - noteStart
            val attack = (localT / 0.004f).coerceIn(0f, 1f)
            val env = exp((-t * 4.5f).toDouble()).toFloat() * attack
            (sin(2.0 * PI * freq * localT).toFloat() * 0.5f +
                sin(2.0 * PI * (freq * 1.5) * localT).toFloat() * 0.28f) * env * 0.45f
        }
    }

    private fun playToneBurst(durationSec: Float, volumeOverride: Float? = null, generator: (Float) -> Float) {
        val vol = (volumeOverride ?: sfxVolume).coerceIn(0f, 1f)
        if (!isAppForeground || activeOneShots.get() >= maxConcurrentOneShots) return
        scope.launch {
            if (activeOneShots.incrementAndGet() > maxConcurrentOneShots) {
                activeOneShots.decrementAndGet()
                return@launch
            }
            var track: AudioTrack? = null
            try {
                val count = (sampleRate * durationSec).toInt().coerceAtLeast(256)
                val pcm = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toFloat() / sampleRate
                    val sample = generator(t) * vol
                    pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                track = runCatching {
                    AudioTrack(
                        sfxAttrs,
                        sfxFmt,
                        pcm.size * 2,
                        AudioTrack.MODE_STATIC,
                        android.media.AudioManager.AUDIO_SESSION_ID_GENERATE
                    )
                }.getOrNull() ?: return@launch
                if (!isAppForeground) return@launch
                val written = track.write(pcm, 0, pcm.size)
                if (written > 0 && isAppForeground) {
                    track.play()
                    delay((durationSec * 1000).toLong() + 35L)
                }
            } catch (_: Throwable) {
                // Ignore playback interruption during teardown
            } finally {
                track?.let { t ->
                    runCatching { t.stop() }
                    runCatching { t.release() }
                }
                activeOneShots.decrementAndGet()
            }
        }
    }

    fun release() {
        ambienceRunning = false
        runCatching {
            ambienceTrack?.stop()
            ambienceTrack?.release()
        }
        ambienceTrack = null
        scope.cancel()
    }
}
