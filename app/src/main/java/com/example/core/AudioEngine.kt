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
    /** 0 = Menu/Prep, 1 = Active Wave, 2 = Horde Swarm, 3 = Boss Encounter */
    @Volatile var musicState: Int = 0
    @Volatile private var ambienceRunning = false
    @Volatile private var ambienceTrack: AudioTrack? = null
    private val activeOneShots = AtomicInteger(0)
    private val maxConcurrentOneShots = 10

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
            val bassNotes = doubleArrayOf(55.0, 55.0, 65.41, 49.0)
            val hordeNotes = doubleArrayOf(110.0, 130.81, 146.83, 123.47, 110.0, 98.0)

            while (ambienceRunning) {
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
                                val env = exp(-frac * 5.2)
                                layer = sin(beatTime * 2.0 * PI * note) * env * 0.34
                                // Subtle metallic tick on offbeats
                                val tickFrac = ((beatTime * 3.2) % 1.0)
                                layer += (Random.nextDouble() * 2.0 - 1.0) * exp(-tickFrac * 42.0) * 0.05
                            }
                            2 -> { // Horde event: urgent ~132 BPM tension synth + alarm pulse
                                val step = ((beatTime * 4.4) % hordeNotes.size)
                                val frac = step - step.toInt()
                                val note = hordeNotes[step.toInt() % hordeNotes.size]
                                val env = exp(-frac * 7.5)
                                val raw = sin(beatTime * 2.0 * PI * note) + 0.35 * sin(beatTime * 2.0 * PI * note * 2.0)
                                layer = raw * env * 0.28
                                val kickFrac = (beatTime * 2.2) % 1.0
                                layer += sin(2.0 * PI * (110.0 - kickFrac * 70.0) * kickFrac) * exp(-kickFrac * 10.0) * 0.26
                            }
                            3 -> { // Boss encounter: heavy ominous fifths + slow war drums
                                val barBeat = (beatTime * 1.85) % 4.0
                                val drumFrac = barBeat - barBeat.toInt()
                                val warDrum = sin(2.0 * PI * (88.0 - drumFrac * 45.0) * drumFrac) * exp(-drumFrac * 6.5) * 0.42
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
                    val sweep = 1180f - t * 4400f
                    val harmonic = sin(2.0 * PI * sweep * t).toFloat() * 0.65f +
                        sin(2.0 * PI * (sweep * 1.5f) * t).toFloat() * 0.28f
                    val spark = (Random.nextFloat() * 2f - 1f) * 0.18f
                    (harmonic + spark) * env * 0.52f
                }
                weaponId == "ax50" -> {
                    val env = exp((-t * 10.5f).toDouble()).toFloat()
                    val crack = (Random.nextFloat() * 2f - 1f) * exp((-t * 28f).toDouble()).toFloat() * 0.8f
                    val boom = sin(2.0 * PI * (135f - t * 380f) * t).toFloat() * 0.72f
                    (crack + boom) * env * 0.58f
                }
                weaponId == "m870" || heavy -> {
                    val env = exp((-t * 14f).toDouble()).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f) * 0.82f
                    val thump = sin(2.0 * PI * (145f - t * 520f) * t).toFloat() * 0.55f
                    (noise + thump) * env * 0.56f
                }
                weaponId == "p226" -> {
                    // Suppressed crisp snap
                    val env = exp((-t * 40f).toDouble()).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f) * 0.42f
                    val pop = sin(2.0 * PI * (380f - t * 2400f) * t).toFloat() * 0.45f
                    (noise + pop) * env * 0.42f
                }
                weaponId == "p90" -> {
                    val env = exp((-t * 36f).toDouble()).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f) * 0.55f
                    val body = sin(2.0 * PI * (320f - t * 1900f) * t).toFloat() * 0.45f
                    (noise + body) * env * 0.45f
                }
                else -> {
                    val env = exp((-t * 26f).toDouble()).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f) * 0.65f
                    val body = sin(2.0 * PI * (255f - t * 1300f) * t).toFloat() * 0.5f
                    (noise + body) * env * 0.52f
                }
            }
        }
    }

    fun playFootstep(sprinting: Boolean = false) {
        if (sfxVolume <= 0.01f) return
        val dur = if (sprinting) 0.06f else 0.07f
        val gain = if (sprinting) 0.22f else 0.14f
        playToneBurst(dur) { t ->
            val env = exp((-t * 42f).toDouble()).toFloat()
            val thud = sin(2.0 * PI * (78f + Random.nextFloat() * 14f) * t).toFloat() * 0.65f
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
        playToneBurst(0.85f) { t ->
            val env = (if (t < 0.12f) t / 0.12f else exp((-(t - 0.12f) * 2.8f).toDouble()).toFloat()).coerceIn(0f, 1f)
            val pitch = 112f - t * 48f + sin(2.0 * PI * 6.5 * t).toFloat() * 9f
            val body = sin(2.0 * PI * pitch * t).toFloat() * 0.55f +
                sin(2.0 * PI * (pitch * 1.49f) * t).toFloat() * 0.35f
            val rasp = (Random.nextFloat() * 2f - 1f) * 0.25f
            (body + rasp) * env * 0.52f
        }
    }

    fun playTelegraphCue(abilityKind: Int) {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.45f) { t ->
            val env = (1f - t / 0.45f).coerceIn(0f, 1f)
            val freq = when (abilityKind) {
                2 -> 240f + t * 880f // Charger rush whine
                1 -> 620f + sin(2.0 * PI * 18.0 * t).toFloat() * 140f // Screamer sonic windup
                3 -> 190f + sin(2.0 * PI * 10.0 * t).toFloat() * 60f // Toxic hiss
                else -> 160f - t * 70f // Slam rumble
            }
            val hiss = if (abilityKind == 3) (Random.nextFloat() * 2f - 1f) * 0.28f else 0f
            (sin(2.0 * PI * freq * t).toFloat() * 0.45f + hiss) * env * 0.4f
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
            val freq = 320f + sin(2.0 * PI * 5.0 * t).toFloat() * 140f
            val env = (1f - t / 0.45f).coerceIn(0f, 1f)
            sin(2.0 * PI * freq * t).toFloat() * env * 0.32f
        }
    }

    fun playPickup() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(0.16f) { t ->
            val freq = if (t < 0.07f) 660.0 else 990.0
            val env = exp((-t * 14f).toDouble()).toFloat()
            sin(2.0 * PI * freq * t).toFloat() * env * 0.3f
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
        playToneBurst(0.28f) { t ->
            val env = (1f - t / 0.28f).coerceIn(0f, 1f)
            val hiss = (Random.nextFloat() * 2f - 1f) * 0.22f
            val servo = sin(2.0 * PI * (180f + t * 240f) * t).toFloat() * 0.25f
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
        playToneBurst(0.55f) { t ->
            val env = exp((-t * 5.2f).toDouble()).toFloat()
            val sub = sin(2.0 * PI * (120f - t * 88f) * t).toFloat() * 0.65f
            val cryo = sin(2.0 * PI * (1380f - t * 2100f) * t).toFloat() * exp((-t * 14f).toDouble()).toFloat() * 0.35f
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
            val freq = when {
                t < 0.22f -> 440.0
                t < 0.44f -> 554.37
                t < 0.66f -> 659.25
                else -> 880.0
            }
            val env = exp((-t * 2.4f).toDouble()).toFloat()
            (sin(2.0 * PI * freq * t).toFloat() * 0.55f +
                sin(2.0 * PI * (freq * 0.5) * t).toFloat() * 0.30f) * env * 0.42f
        }
    }

    private fun playToneBurst(durationSec: Float, volumeOverride: Float? = null, generator: (Float) -> Float) {
        val vol = (volumeOverride ?: sfxVolume).coerceIn(0f, 1f)
        if (activeOneShots.get() >= maxConcurrentOneShots) return
        activeOneShots.incrementAndGet()
        scope.launch {
            var track: AudioTrack? = null
            try {
                val count = (sampleRate * durationSec).toInt().coerceAtLeast(256)
                val pcm = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toFloat() / sampleRate
                    val sample = generator(t) * vol
                    pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val fmt = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                track = runCatching {
                    AudioTrack(
                        attrs,
                        fmt,
                        pcm.size * 2,
                        AudioTrack.MODE_STATIC,
                        android.media.AudioManager.AUDIO_SESSION_ID_GENERATE
                    )
                }.getOrNull() ?: return@launch
                val written = track.write(pcm, 0, pcm.size)
                if (written > 0) {
                    track.play()
                    delay((durationSec * 1000).toLong() + 40L)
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
