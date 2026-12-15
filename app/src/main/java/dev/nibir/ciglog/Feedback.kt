package dev.nibir.ciglog

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool

// One preloaded pool shared by the activity and the home-screen receiver.
class Feedback(private val app: CigLog) {
    private val preferences = app.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    private val audio = app.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val loaded = mutableSetOf<Int>()
    private var waiting: Int? = null
    private var playing = 0

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            synchronized(this) {
                if (status == 0) {
                    loaded.add(id)
                    if (id == waiting) play(id)
                }
            }
        }
    }
    private val ignition = pool.load(app, R.raw.ignite, 1)
    private val undo = pool.load(app, R.raw.undo, 1)
    private val lid = pool.load(app, R.raw.lid, 1)
    private val slide = pool.load(app, R.raw.slide, 1)

    @Synchronized private fun play(id: Int) {
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            !preferences.getBoolean("sound", true)) return
        if (id !in loaded) {
            waiting = id
            return
        }
        waiting = null
        if (playing != 0) pool.stop(playing)
        playing = pool.play(id, .62f, .62f, 1, 0, 1f)
    }

    fun light() = play(ignition)
    fun undo() = play(undo)
    fun drawFromPack() = play(slide)
    fun closePack() = play(lid)
}
