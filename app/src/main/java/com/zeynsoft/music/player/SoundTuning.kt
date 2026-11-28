package com.zeynsoft.music.player

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.util.Log

/**
 * Built-in sound tuning, always on and not shown in the UI.
 *
 * Follows the listener-preference research behind the Harman target curve: a gentle low-frequency
 * shelf (about +3 dB) and a little extra air on top (about +2 dB), applied before a limiter at -1 dBFS
 * (the same ceiling Spotify uses for its loudness normalization) so boosted songs never clip.
 *
 * Android 9+: DynamicsProcessing (multi-band pre-EQ + limiter).
 * Android 8: the platform Equalizer with milder gains (it has no limiter).
 */
object SoundTuning {
    private const val TAG = "ZeynSound"

    /** Upper edge of each EQ band (Hz) and its gain (dB). */
    private val BANDS = listOf(
        60f to 3.5f,     // sub bass
        120f to 3.0f,    // bass punch
        250f to 1.0f,    // warmth
        2000f to 0f,     // mids untouched (vocals stay natural)
        6000f to 0.5f,   // presence
        20000f to 2.0f,  // air / sparkle
    )
    private const val INPUT_GAIN_DB = -2.5f   // headroom for the boost

    private var dynamics: Any? = null
    private var eq: Equalizer? = null

    fun attach(audioSessionId: Int) {
        release()
        if (audioSessionId == 0) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 28) attachDynamics(audioSessionId) else attachEqualizer(audioSessionId)
        }.onFailure { Log.w(TAG, "sound tuning unavailable: ${it.message}") }
    }

    private fun attachDynamics(session: Int) {
        if (Build.VERSION.SDK_INT < 28) return
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,                       // stereo
            true, BANDS.size,        // pre-EQ
            false, 0,                // multi-band compressor
            false, 0,                // post-EQ
            true,                    // limiter
        ).setPreferredFrameDuration(10f).build()
        val dp = DynamicsProcessing(0, session, config)
        for (ch in 0 until 2) {
            dp.setInputGainbyChannel(ch, INPUT_GAIN_DB)
            val pre = DynamicsProcessing.Eq(true, true, BANDS.size)
            BANDS.forEachIndexed { i, (cutoff, gain) ->
                pre.setBand(i, DynamicsProcessing.EqBand(true, cutoff, gain))
            }
            dp.setPreEqByChannelIndex(ch, pre)
            // Limiter: attack 5 ms, release 100 ms, ratio 10:1, threshold -1 dB, no post gain.
            dp.setLimiterByChannelIndex(ch, DynamicsProcessing.Limiter(true, true, 0, 5f, 100f, 10f, -1f, 0f))
        }
        dp.enabled = true
        dynamics = dp
        Log.i(TAG, "sound tuning on (DynamicsProcessing, session $session)")
    }

    private fun attachEqualizer(session: Int) {
        val e = Equalizer(0, session)
        val (minLevel, maxLevel) = e.bandLevelRange.let { it[0] to it[1] }
        for (b in 0 until e.numberOfBands) {
            val centerHz = e.getCenterFreq(b.toShort()) / 1000f
            // No limiter on this path, so use about 60% of the gains.
            val gainDb = when {
                centerHz < 150 -> 2.0f
                centerHz < 400 -> 0.6f
                centerHz < 5000 -> 0f
                else -> 1.2f
            }
            val level = (gainDb * 100).toInt().coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()
            e.setBandLevel(b.toShort(), level)
        }
        e.enabled = true
        eq = e
        Log.i(TAG, "sound tuning on (Equalizer, session $session)")
    }

    fun release() {
        if (Build.VERSION.SDK_INT >= 28) (dynamics as? DynamicsProcessing)?.release()
        dynamics = null
        eq?.release(); eq = null
    }
}
