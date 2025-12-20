package com.monoc.musicplayer.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.monoc.musicplayer.MainActivity
import com.monoc.musicplayer.R
import com.monoc.musicplayer.data.local.MusicDatabase
import com.monoc.musicplayer.data.repository.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MusicAlarmService : Service() {
    
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null
    private var serviceJob: Job? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main)
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        
        // Acquire wake lock to keep device awake
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "MonocMusicPlayer:AlarmWakeLock"
        )
        wakeLock?.acquire(10 * 60 * 1000L) // 10 minutes max
        
        // Get vibrator
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val alarmId = intent?.getLongExtra(AlarmReceiver.EXTRA_ALARM_ID, -1L) ?: -1L
        
        when (intent?.action) {
            ACTION_STOP -> {
                stopAlarm()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                snoozeAlarm(alarmId)
                return START_NOT_STICKY
            }
        }
        
        if (alarmId == -1L) {
            stopSelf()
            return START_NOT_STICKY
        }
        
        startForeground(NOTIFICATION_ID, createNotification(alarmId))
        playAlarm(alarmId)
        
        return START_STICKY
    }
    
    private fun playAlarm(alarmId: Long) {
        serviceJob = serviceScope.launch {
            val database = MusicDatabase.getDatabase(this@MusicAlarmService)
            val alarm = database.musicAlarmDao().getAlarmById(alarmId)
            
            if (alarm == null) {
                stopSelf()
                return@launch
            }
            
            // Get song URI
            val repository = MusicRepository(this@MusicAlarmService)
            val songs = repository.getAllSongs().first()
            val song = songs.find { it.id == alarm.songId }
            
            if (song == null) {
                stopSelf()
                return@launch
            }
            
            // Start vibration pattern
            startVibration()
            
            // Set up audio
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.setStreamVolume(
                AudioManager.STREAM_ALARM,
                (audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM) * alarm.volume).toInt(),
                0
            )
            
            // Initialize media player
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(this@MusicAlarmService, song.uri)
                isLooping = true
                prepare()
                
                // Seek to specified position
                if (alarm.startPosition > 0) {
                    seekTo(alarm.startPosition.toInt())
                }
                
                // Fade in
                setVolume(0f, 0f)
                start()
                
                // Gradually increase volume
                launch {
                    val fadeSteps = 20
                    val stepDelay = alarm.fadeInDuration.toLong() / fadeSteps
                    for (i in 1..fadeSteps) {
                        delay(stepDelay)
                        val volume = i.toFloat() / fadeSteps
                        try {
                            setVolume(volume, volume)
                        } catch (e: Exception) {
                            break
                        }
                    }
                }
            }
            
            // Reschedule if repeating
            if (alarm.isRepeating()) {
                // Schedule next alarm
                AlarmReceiver.scheduleAlarm(this@MusicAlarmService, alarm)
            } else {
                // Disable one-time alarm
                database.musicAlarmDao().setAlarmEnabled(alarmId, false)
            }
        }
    }
    
    private fun startVibration() {
        val pattern = longArrayOf(0, 500, 500, 500)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }
    
    private fun stopAlarm() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
        vibrator?.cancel()
        serviceJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    
    private fun snoozeAlarm(alarmId: Long) {
        serviceScope.launch {
            val database = MusicDatabase.getDatabase(this@MusicAlarmService)
            val alarm = database.musicAlarmDao().getAlarmById(alarmId)
            
            if (alarm != null) {
                // Schedule snooze alarm (5 minutes later)
                val snoozeAlarm = alarm.copy(
                    id = 0, // Create new temporary alarm
                    hour = -1, // Mark as snooze
                    minute = 5
                )
                // Just schedule it to go off in 5 minutes
                val snoozeIntent = Intent(this@MusicAlarmService, AlarmReceiver::class.java).apply {
                    putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    this@MusicAlarmService,
                    (alarmId.toInt() + 1000),
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                
                val alarmManager = getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                alarmManager.setAlarmClock(
                    android.app.AlarmManager.AlarmClockInfo(
                        System.currentTimeMillis() + 5 * 60 * 1000,
                        pendingIntent
                    ),
                    pendingIntent
                )
            }
        }
        stopAlarm()
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Music Alarm",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Music alarm notifications"
                enableVibration(true)
                setSound(null, null)
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(alarmId: Long): Notification {
        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            this, 0, mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val stopIntent = Intent(this, MusicAlarmService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val snoozeIntent = Intent(this, MusicAlarmService::class.java).apply {
            action = ACTION_SNOOZE
            putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
        }
        val snoozePendingIntent = PendingIntent.getService(
            this, 2, snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("⏰ ミュージックアラーム")
            .setContentText("起きる時間です！")
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentIntent(mainPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(mainPendingIntent, true)
            .setOngoing(true)
            .addAction(R.drawable.ic_close, "停止", stopPendingIntent)
            .addAction(R.drawable.ic_sleep_timer, "スヌーズ (5分)", snoozePendingIntent)
            .build()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        mediaPlayer?.release()
        mediaPlayer = null
        vibrator?.cancel()
        wakeLock?.release()
        serviceJob?.cancel()
    }
    
    companion object {
        const val CHANNEL_ID = "music_alarm_channel"
        const val NOTIFICATION_ID = 2001
        const val ACTION_STOP = "com.monoc.musicplayer.STOP_ALARM"
        const val ACTION_SNOOZE = "com.monoc.musicplayer.SNOOZE_ALARM"
    }
}
