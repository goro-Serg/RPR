package com.example.rpr.radio

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.example.rpr.MainActivity
import com.example.rpr.R
import kotlinx.coroutines.*
import kotlinx.coroutines.isActive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class RadioService : Service() {
	init {
		Log.d("RadioService", "=== RadioService constructor called ===")
	}
	
	private val binder = LocalBinder()
	private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
	
	private var exoPlayer: ExoPlayer? = null
	private var currentUrl: String? = null
	var currentTitle: String = ""
	private var volume: Float = 1f
	private var recordingJob: Job? = null
	private var reminderJob: Job? = null
	
	companion object {
		const val ACTION_METADATA = "com.example.rpr.METADATA_UPDATE"
		private const val CHANNEL_ID = "RPR_CHANNEL"
		private const val NOTIF_ID = 1
		private const val REMINDER_INTERVAL_MS = 30000L // 30 секунд
	}
	
	inner class LocalBinder : Binder() {
		fun getService(): RadioService = this@RadioService
	}
	
	override fun onBind(intent: Intent): IBinder {
		Log.d("RadioService", "=== onBind called ===")
		return binder
	}
	
	override fun onCreate() {
		super.onCreate()
		try {
			createChannel()
			startForeground(NOTIF_ID, buildNotification("Готов к воспроизведению"))
			Log.d("RadioService", "Service created successfully")
		} catch (e: Exception) {
			Log.e("RadioService", "Error creating service", e)
		}
	}
	
	fun startPlayback(url: String) {
		Log.d("RadioService", "startPlayback called with URL: $url")
		currentUrl = url
		
		try {
			if (exoPlayer == null) {
				Log.d("RadioService", "Creating new ExoPlayer instance")
				exoPlayer = ExoPlayer.Builder(this).build()
			}
			
			Log.d("RadioService", "Creating MediaItem from URL: $url")
			val mediaItem = MediaItem.fromUri(url)
			
			exoPlayer?.let { player ->
				Log.d("RadioService", "Setting media item and preparing player")
				player.setMediaItem(mediaItem)
				player.prepare()
				player.play()
				Log.d("RadioService", "Player prepared and started playing")
			} ?: run {
				Log.e("RadioService", "ExoPlayer is null after creation")
			}
			
			updateNotification("Воспроизведение")
			Log.d("RadioService", "Playback started successfully")
		} catch (e: Exception) {
			Log.e("RadioService", "Error in startPlayback", e)
			updateNotification("Ошибка воспроизведения")
		}
	}
	
	fun stopPlayback() {
		Log.d("RadioService", "stopPlayback called")
		exoPlayer?.stop()
		currentUrl = null
		currentTitle = ""
		updateNotification("Остановлено")
		Log.d("RadioService", "Playback stopped successfully")
	}
	
	fun setVolume(volume: Float) {
		this.volume = volume.coerceIn(0f, 1f)
		exoPlayer?.volume = volume.coerceIn(0f, 1f)
		Log.d("RadioService", "Volume set to: ${exoPlayer?.volume}")
	}

	fun startRecording(stationName: String = "") {
		Log.d("RadioService", "startRecording called, currentUrl: $currentUrl, stationName: $stationName")
		val url = currentUrl ?: run {
			Log.e("RadioService", "startRecording failed: no current URL")
			return
		}
		if (recordingJob?.isActive == true) {
			Log.d("RadioService", "startRecording failed: recording already active")
			return
		}

		Log.d("RadioService", "Starting recording for URL: $url, station: $stationName")
		recordingJob = serviceScope.launch {
			recordStream(url, stationName)
		}
		startReminderLoop()
		updateNotification("Запись…")
		Log.d("RadioService", "Recording started successfully")
	}

	fun stopRecording() {
		Log.d("RadioService", "stopRecording called")
		recordingJob?.cancel()
		recordingJob = null
		stopReminderLoop()
		updateNotification("Запись остановлена")
		Log.d("RadioService", "Recording stopped successfully")
	}

	private fun createChannel() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			val channel = NotificationChannel(
				CHANNEL_ID,
				"RPR Playback",
				NotificationManager.IMPORTANCE_LOW
			)
			(getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
				.createNotificationChannel(channel)
		}
	}

	private fun buildNotification(state: String): Notification {
		val pendingIntent = PendingIntent.getActivity(
			this, 0, Intent(this, MainActivity::class.java),
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
		)

		val stopRecIntent = Intent(this, RadioService::class.java).apply {
			action = "STOP_RECORDING"
		}
		val stopRecPending = PendingIntent.getService(
			this, 1, stopRecIntent,
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
		)

		val builder = NotificationCompat.Builder(this, CHANNEL_ID)
			.setSmallIcon(R.drawable.ic_antenna)
			.setContentTitle("RPR")
			.setContentText("${if (currentTitle.isBlank()) state else currentTitle}")
			.setContentIntent(pendingIntent)
			.setOngoing(true)
			.addAction(0, "Стоп запись", stopRecPending)

		return builder.build()
	}

	private fun updateNotification(state: String) {
		val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
		nm.notify(NOTIF_ID, buildNotification(state))
	}

	override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
		if (intent?.action == "STOP_RECORDING") {
			stopRecording()
		}
		if (intent?.action == "REMINDER_STOP") {
			stopRecording()
		}
		if (intent?.action == "REMINDER_CONTINUE") {
			startReminderLoop()
		}
		return START_STICKY
	}

	private fun startReminderLoop() {
		stopReminderLoop()
		reminderJob = serviceScope.launch {
			while (isActive && recordingJob?.isActive == true) {
				delay(REMINDER_INTERVAL_MS)
				showContinueRecordingNotification()
			}
		}
	}

	private fun stopReminderLoop() {
		reminderJob?.cancel()
		reminderJob = null
	}

	private fun showContinueRecordingNotification() {
		val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
		
		val continueIntent = Intent(this, RadioService::class.java).apply {
			action = "REMINDER_CONTINUE"
		}
		val continuePending = PendingIntent.getService(
			this, 2, continueIntent,
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
		)
		
		val stopIntent = Intent(this, RadioService::class.java).apply {
			action = "REMINDER_STOP"
		}
		val stopPending = PendingIntent.getService(
			this, 3, stopIntent,
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
		)
		
		val reminderNotification = NotificationCompat.Builder(this, CHANNEL_ID)
			.setSmallIcon(R.drawable.ic_antenna)
			.setContentTitle("RPR - Запись")
			.setContentText("Запись продолжается... Нажмите для управления")
			.setPriority(NotificationCompat.PRIORITY_HIGH)
			.addAction(0, "Продолжить", continuePending)
			.addAction(0, "Остановить", stopPending)
			.build()
		
		nm.notify(NOTIF_ID + 1, reminderNotification)
	}

	private suspend fun recordStream(url: String, stationName: String) = withContext(Dispatchers.IO) {
		val req = Request.Builder()
			.url(url)
			.build()
		
		val client = OkHttpClient.Builder()
			.connectTimeout(30, TimeUnit.SECONDS)
			.readTimeout(0, TimeUnit.SECONDS) // Бесконечное чтение для стрима
			.build()
		
		client.newCall(req).execute().use { response ->
			if (!response.isSuccessful) {
				Log.e("RadioService", "HTTP error: ${response.code}")
				return@withContext
			}
			
			val ext = "mp3"
			
			val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "RPR")
			if (!dir.exists()) dir.mkdirs()
			val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())
			val stationPrefix = if (stationName.isNotBlank()) "${stationName}_" else ""
			val name = "${stationPrefix}${timestamp}"
			val outFile = File(dir, "$name.$ext")
			
			Log.d("RadioService", "Recording to file: ${outFile.absolutePath}")
			
			val body = response.body
			if (body != null) {
				val inputStream = body.byteStream()
				val outputStream = FileOutputStream(outFile)
				
				val buffer = ByteArray(8192)
				var totalBytes = 0L
				
				try {
					while (isActive) {
						val bytesRead = inputStream.read(buffer)
						if (bytesRead == -1) break
						outputStream.write(buffer, 0, bytesRead)
						totalBytes += bytesRead
						
						// Логируем прогресс каждые 100KB
						if (totalBytes % 102400 == 0L) {
							Log.d("RadioService", "Recorded ${totalBytes / 1024} KB")
						}
					}
					Log.d("RadioService", "Recording completed. Total bytes: $totalBytes")
				} finally {
					outputStream.close()
					inputStream.close()
				}
			}
		}
	}

	override fun onDestroy() {
		super.onDestroy()
		recordingJob?.cancel()
		reminderJob?.cancel()
		exoPlayer?.release()
		serviceScope.cancel()
	}
}


