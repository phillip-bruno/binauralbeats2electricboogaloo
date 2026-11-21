package com.wolfcola.binaural.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.wolfcola.binaural.BinauralApp
import com.wolfcola.binaural.MainActivity

/**
 * mediaPlayback foreground service. Media3 promotes/demotes it automatically from the player
 * state (playing → foreground; paused → background with notification; IDLE → no notification),
 * so this class never calls startForeground/stopForeground itself.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // IDLE (stopped / sleep timer finished / error) → remove the notification entirely.
        setShowNotificationForIdlePlayer(SHOW_NOTIFICATION_FOR_IDLE_PLAYER_NEVER)
        val container = (application as BinauralApp).container
        val activityIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = CommandButton.Builder(CommandButton.ICON_STOP)
            .setPlayerCommand(Player.COMMAND_STOP)
            .setDisplayName("Stop")
            .build()
        session = MediaSession.Builder(this, container.player)
            .setSessionActivity(activityIntent)
            .setMediaButtonPreferences(listOf(stop))
            .setCallback(object : MediaSession.Callback {
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    isForPlayback: Boolean,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(
                        listOf(MediaItem.Builder().setMediaId(BinauralPlayer.MEDIA_ID).build()), 0, 0L,
                    )
                )
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}
