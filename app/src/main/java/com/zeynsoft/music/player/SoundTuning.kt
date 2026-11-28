package com.zeynsoft.music.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Built-in sound tuning, always on and not shown in the UI.
 *
 * 1. Loudness normalization: YouTube reports each track's loudness against its -14 LUFS target.
 *    Louder tracks are turned down by that amount, so songs play at a consistent level (like Spotify).
 *    Quiet tracks are not turned up (no true-peak limiter in this chain, so boosting could clip).
 * 2. A gentle low shelf around 105 Hz (+4 dB) on headphones, following the Harman listener-preference
 *    research (Olive & Welti, AES 2013-2019): most listeners prefer this over flat, and most tastes fall
 *    within about +-3 dB of it. Treble stays almost flat (+1 dB above 10 kHz); research shows no average
 *    preference for brighter treble, and earbuds often already peak in the sibilance range.
 * 3. Per output: full shelf on headphones, a smaller one on Bluetooth speakers, none on the phone speaker
 *    (micro speakers cannot reproduce it and their protection amplifier would pump).
 *
 * Headroom: input gain = -(loudness above target, if positive) - (largest boost of the preset), so the EQ
 * itself can never push a track into clipping. The DynamicsProcessing limiter is RMS based and stays only
 * as a safety net.
 */
object SoundTuning {
    private const val TAG = "ZeynSound"

    enum class Route { HEADPHONES, BT_SPEAKER, SPEAKER, OFF }

    /** Pre-EQ bands: upper edge (Hz) to gain (dB). The last edge is at or above Nyquist so every bin is set. */
    private val PRESETS = mapOf(
        Route.HEADPHONES to listOf(
            60f to 4.0f, 80f to 3.3f, 100f to 2.6f, 125f to 1.8f, 150f to 1.0f, 200f to 0.5f,
            300f to 0.1f, 10000f to 0f, 24000f to 1.0f,
        ),
        Route.BT_SPEAKER to listOf(60f to 1.5f, 100f to 1.0f, 150f to 0.4f, 300f to 0f, 24000f to 0f),
        Route.SPEAKER to listOf(24000f to 0f),
        Route.OFF to listOf(24000f to 0f),
    )
    private const val BANDS = 9  // DynamicsProcessing band count is fixed at creation; unused bands repeat 0 dB.

    private var dynamics: Any? = null
    private var eq: Equalizer? = null
    private var appContext: Context? = null
    private var route = Route.HEADPHONES
    private var trackLoudnessDb = 0.0
    private val main = Handler(Looper.getMainLooper())

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = refreshRoute()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = refreshRoute()
    }

    fun attach(context: Context, audioSessionId: Int) {
        release()
        if (audioSessionId == 0) return
        appContext = context.applicationContext
        runCatching {
            if (Build.VERSION.SDK_INT >= 28) attachDynamics(audioSessionId) else attachEqualizer(audioSessionId)
        }.onFailure { Log.w(TAG, "sound tuning unavailable: ${it.message}") }
        context.getSystemService(AudioManager::class.java)?.registerAudioDeviceCallback(deviceCallback, main)
        refreshRoute()
    }

    /** Loudness of the track that is playing now, in dB above the -14 LUFS target (null if unknown). */
    fun setTrackLoudness(db: Double?) {
        trackLoudnessDb = db ?: 0.0
        apply()
    }

    private fun refreshRoute() {
        val am = appContext?.getSystemService(AudioManager::class.java) ?: return
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        route = pickRoute(outputs)
        Log.i(TAG, "output route: $route")
        apply()
    }

    /** Media goes to the most recently connected external device; pick by the usual Android priority. */
    private fun pickRoute(outputs: Array<AudioDeviceInfo>): Route {
        val types = outputs.map { it.type }.toSet()
        val bt = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == 26 /* BLE headset */ || it.type == 27 /* BLE speaker */ }
        if (bt != null) {
            if (bt.type == 27) return Route.BT_SPEAKER
            if (bt.type == 26) return Route.HEADPHONES
            return if (looksLikeSpeaker(bt.productName?.toString().orEmpty())) Route.BT_SPEAKER else Route.HEADPHONES
        }
        if (AudioDeviceInfo.TYPE_HEARING_AID in types) return Route.OFF
        val wiredOrUsb = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE,
        )
        if (types.any { it in wiredOrUsb }) return Route.HEADPHONES
        return Route.SPEAKER
    }

    /** Bluetooth speakers and car kits by name (the Bluetooth class needs an extra permission). */
    private val speakerName = Regex(
        """speaker|soundlink|boom|flip|charge|xtreme|pulse|partybox|soundcore motion|srs-|soundbar|car|auto|""" +
            """sync|uconnect|mylink|stereo|home|nest|echo|homepod|sonos|marshall (acton|stanmore|woburn|emberton)""",
        RegexOption.IGNORE_CASE,
    )
    private fun looksLikeSpeaker(name: String) = speakerName.containsMatchIn(name)

    private fun apply() {
        val bands = PRESETS.getValue(route)
        val maxBoost = bands.maxOf { it.second }.coerceAtLeast(0f)
        val inputGain = (-(trackLoudnessDb.coerceAtLeast(0.0)) - maxBoost).toFloat()
        if (Build.VERSION.SDK_INT >= 28) (dynamics as? DynamicsProcessing)?.let { dp ->
            runCatching {
                dp.setInputGainAllChannelsTo(inputGain)
                for (i in 0 until BANDS) {
                    val (edge, gain) = bands.getOrNull(i) ?: (24000f to 0f)
                    dp.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, edge, gain))
                }
            }
        }
        eq?.let { applyEqualizer(it, bands, inputGain) }
        Log.i(TAG, "route=$route loudness=${"%.1f".format(trackLoudnessDb)} dB inputGain=${"%.1f".format(inputGain)} dB")
    }

    private fun attachDynamics(session: Int) {
        if (Build.VERSION.SDK_INT < 28) return
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,
            true, BANDS,   // pre-EQ
            false, 0,      // multi-band compressor
            false, 0,      // post-EQ
            true,          // limiter (RMS based safety net)
        ).setPreferredFrameDuration(20f).build()   // 20 ms: about 45 Hz per bin, enough to shape a shelf at 105 Hz
        val dp = DynamicsProcessing(0, session, config)
        for (ch in 0 until 2) {
            dp.setLimiterByChannelIndex(ch, DynamicsProcessing.Limiter(true, true, 0, 5f, 100f, 10f, -1f, 0f))
        }
        dp.enabled = true
        dynamics = dp
        Log.i(TAG, "sound tuning on (DynamicsProcessing, session $session)")
    }

    private fun attachEqualizer(session: Int) {
        val e = Equalizer(0, session)
        e.enabled = true
        eq = e
        Log.i(TAG, "sound tuning on (Equalizer, session $session)")
    }

    /** Android 8: no input gain or limiter, so only a milder shelf and no normalization. */
    private fun applyEqualizer(e: Equalizer, bands: List<Pair<Float, Float>>, @Suppress("UNUSED_PARAMETER") inputGain: Float) {
        runCatching {
            val (minLevel, maxLevel) = e.bandLevelRange.let { it[0] to it[1] }
            for (b in 0 until e.numberOfBands) {
                val centerHz = e.getCenterFreq(b.toShort()) / 1000f
                val gainDb = (bands.firstOrNull { centerHz <= it.first }?.second ?: 0f) * 0.5f
                e.setBandLevel(b.toShort(), (gainDb * 100).toInt().coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort())
            }
        }
    }

    fun release() {
        appContext?.getSystemService(AudioManager::class.java)?.unregisterAudioDeviceCallback(deviceCallback)
        if (Build.VERSION.SDK_INT >= 28) (dynamics as? DynamicsProcessing)?.release()
        dynamics = null
        eq?.release(); eq = null
    }
}
