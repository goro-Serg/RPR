package com.example.rpr

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rpr.radio.RadioService

class MainActivity : ComponentActivity() {
    private var radioService: RadioService? = null
    private var isBound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(className: ComponentName, service: IBinder) {
            val binder = service as RadioService.LocalBinder
            radioService = binder.getService()
            isBound = true
            Log.d("MainActivity", "Service connected")
        }

        override fun onServiceDisconnected(arg0: ComponentName) {
            isBound = false
            Log.d("MainActivity", "Service disconnected")
        }
    }

    private val metadataReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == RadioService.ACTION_METADATA) {
                val title = intent.getStringExtra("title") ?: ""
                Log.d("MainActivity", "Received metadata: $title")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val stations = loadStationsFromPrefs()
        
        // Если это первый запуск, сохраняем дефолтные станции
        if (stations.isEmpty()) {
            val defaultStations = getDefaultStations()
            saveStationsToPrefs(defaultStations)
            Log.d("MainActivity", "First run: saved default stations")
        }
        
        val intent = Intent(this, RadioService::class.java)
        try {
            bindService(intent, connection, Context.BIND_AUTO_CREATE)
            Log.d("MainActivity", "Service binding initiated")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error binding service: ${e.message}")
        }

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colors.background
                ) {
                    SimpleAppUI(
                        isServiceReady = isBound,
                        initialStations = stations,
                        onPlay = { url ->
                            try {
                                if (isBound) {
                                    radioService?.startPlayback(url)
                                    Log.d("MainActivity", "Starting playback for URL: $url")
                                } else {
                                    Log.e("MainActivity", "Service not bound, cannot start playback")
                                }
                            } catch (e: Exception) {
                                Log.e("MainActivity", "Error starting playback: ${e.message}")
                            }
                        },
                        onStop = {
                            try {
                                if (isBound) {
                                    radioService?.stopPlayback()
                                    Log.d("MainActivity", "Stopping playback")
                                } else {
                                    Log.e("MainActivity", "Service not bound, cannot stop playback")
                                }
                            } catch (e: Exception) {
                                Log.e("MainActivity", "Error stopping playback: ${e.message}")
                            }
                        },
                        onStartRecording = { stationName ->
                            try {
                                if (isBound) {
                                    radioService?.startRecording(stationName)
                                    Log.d("MainActivity", "Starting recording for station: $stationName")
                                } else {
                                    Log.e("MainActivity", "Service not bound, cannot start recording")
                                }
                            } catch (e: Exception) {
                                Log.e("MainActivity", "Error starting recording: ${e.message}")
                            }
                        },
                        onStopRecording = {
                            try {
                                if (isBound) {
                                    radioService?.stopRecording()
                                    Log.d("MainActivity", "Stopping recording")
                                } else {
                                    Log.e("MainActivity", "Service not bound, cannot stop recording")
                                }
                            } catch (e: Exception) {
                                Log.e("MainActivity", "Error stopping recording: ${e.message}")
                            }
                        },
                        onSetVolume = { volume ->
                            try {
                                if (isBound) {
                                    radioService?.setVolume(volume)
                                    Log.d("MainActivity", "Setting volume: $volume")
                                } else {
                                    Log.e("MainActivity", "Service not bound, cannot set volume")
                                }
                            } catch (e: Exception) {
                                Log.e("MainActivity", "Error setting volume: ${e.message}")
                            }
                        },
                        onStationsChanged = { newStations ->
                            saveStationsToPrefs(newStations)
                        },
                        currentTitle = radioService?.currentTitle ?: ""
                    )
                }
            }
        }

        try {
            val filter = IntentFilter(RadioService.ACTION_METADATA)
            registerReceiver(metadataReceiver, filter)
            Log.d("MainActivity", "Broadcast receiver registered")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error registering broadcast receiver: ${e.message}")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            if (isBound) {
                unbindService(connection)
                isBound = false
                Log.d("MainActivity", "Service unbound")
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error unbinding service: ${e.message}")
        }
        
        try {
            unregisterReceiver(metadataReceiver)
            Log.d("MainActivity", "Broadcast receiver unregistered")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error unregistering broadcast receiver: ${e.message}")
        }
    }

    private fun loadStationsFromPrefs(): List<Station> {
        val prefs = getSharedPreferences("RPRPrefs", Context.MODE_PRIVATE)
        val stationsJson = prefs.getString("stations", null)
        Log.d("MainActivity", "Loading stations from prefs: $stationsJson")
        
        return if (stationsJson != null && stationsJson.isNotEmpty()) {
            try {
                val stations = stationsJson.split("|").filter { it.isNotEmpty() }.mapNotNull { stationData ->
                    val parts = stationData.split(":", limit = 2)
                    if (parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) {
                        Station(parts[0], parts[1])
                    } else {
                        Log.w("MainActivity", "Invalid station data: $stationData")
                        null
                    }
                }
                if (stations.isNotEmpty()) {
                    Log.d("MainActivity", "Loaded ${stations.size} stations from prefs")
                    stations
                } else {
                    Log.w("MainActivity", "No valid stations found in prefs, using defaults")
                    getDefaultStations()
                }
            } catch (e: Exception) {
                Log.e("MainActivity", "Error parsing stations: ${e.message}")
                getDefaultStations()
            }
        } else {
            Log.d("MainActivity", "No stations in prefs, using defaults")
            getDefaultStations()
        }
    }

    private fun saveStationsToPrefs(stations: List<Station>) {
        val prefs = getSharedPreferences("RPRPrefs", Context.MODE_PRIVATE)
        val stationsJson = stations.joinToString("|") { "${it.name}:${it.url}" }
        prefs.edit().putString("stations", stationsJson).apply()
        Log.d("MainActivity", "Saved ${stations.size} stations to preferences: $stationsJson")
    }

    private fun getDefaultStations(): List<Station> {
        return listOf(
            Station("Серебряный дождь", "https://silverrain.hostingradio.ru/silver128.mp3"),
            Station("Lounge96", "https://edge1.radyotvonline.net/shoutcast/play/loungefm"),
            Station("KisKis", "https://kisskiss.fluidstream.eu/KKItalia.aac?id=AR0CcG2Lwe&FLID=1")
        )
    }
}

data class Station(
    val name: String,
    val url: String
)

@Composable
fun SimpleStationItem(
    station: Station,
    isPlaying: Boolean,
    isRecording: Boolean,
    onPlay: () -> Unit,
    onRecord: () -> Unit,
    onDelete: () -> Unit
) {
    val backgroundColor = when {
        isPlaying -> Color(0xFF4CAF50)
        else -> Color(0xFFE0E0E0)
    }
    
    val textColor = if (isPlaying) Color.White else Color.Black
    val iconColor = if (isPlaying) Color.White else Color.Black

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(backgroundColor)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = station.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
                
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Text(
                        text = "🗑",
                        fontSize = 16.sp,
                        color = iconColor
                    )
                }
            }
            
            Text(
                text = station.url,
                fontSize = 12.sp,
                color = if (isPlaying) Color.White else Color.Gray,
                modifier = Modifier.padding(top = 4.dp)
            )
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            ) {
                Button(
                    onClick = onPlay,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = if (isPlaying) Color(0xFF1565C0) else Color(0xFF2196F3)
                    )
                ) {
                    Text(
                        text = if (isPlaying) "⏸" else "▶",
                        color = Color.White,
                        fontSize = 16.sp
                    )
                }
                
                Spacer(modifier = Modifier.width(8.dp))
                
                Button(
                    onClick = onRecord,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = if (isRecording) Color(0xFFB71C1C) else Color(0xFFF44336)
                    )
                ) {
                    Text(
                        text = if (isRecording) "⏹" else "🔴",
                        color = Color.White,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SimpleAppUI(
    isServiceReady: Boolean,
    initialStations: List<Station>,
    onPlay: (String) -> Unit,
    onStop: () -> Unit,
    onStartRecording: (String) -> Unit,
    onStopRecording: () -> Unit,
    onSetVolume: (Float) -> Unit,
    onStationsChanged: (List<Station>) -> Unit,
    currentTitle: String
) {
    var stations by remember { mutableStateOf(initialStations.ifEmpty { listOf(Station("Серебряный дождь", "https://silverrain.hostingradio.ru/silver128.mp3"), Station("Lounge96", "https://edge1.radyotvonline.net/shoutcast/play/loungefm"), Station("KisKis", "https://kisskiss.fluidstream.eu/KKItalia.aac?id=AR0CcG2Lwe&FLID=1")) }) }
    var currentlyPlayingStation by remember { mutableStateOf<Station?>(null) }
    var currentlyRecordingStation by remember { mutableStateOf<Station?>(null) }
    var newStationName by remember { mutableStateOf("") }
    var newStationUrl by remember { mutableStateOf("") }
    var volume by remember { mutableStateOf(0.5f) }

    fun addStation() {
        if (newStationName.isNotBlank() && newStationUrl.isNotBlank()) {
            val newStation = Station(newStationName, newStationUrl)
            stations = (stations + newStation).toMutableList()
            newStationName = ""
            newStationUrl = ""
            onStationsChanged(stations)
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                elevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🔊",
                        fontSize = 24.sp,
                        modifier = Modifier.padding(end = 16.dp)
                    )
                    
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Громкость: ${(volume * 100).toInt()}%",
                            fontSize = 14.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        
                        Slider(
                            value = volume,
                            onValueChange = { 
                                volume = it
                                onSetVolume(it)
                            },
                            valueRange = 0f..1f,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(16.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "RPR - Radio Player Recorder",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2196F3)
                        )
                        if (currentTitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Сейчас играет: $currentTitle",
                                fontSize = 14.sp,
                                color = Color.Gray
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Радиостанции (${stations.size})",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                        
                        stations.forEach { station ->
                            SimpleStationItem(
                                station = station,
                                isPlaying = currentlyPlayingStation == station,
                                isRecording = currentlyRecordingStation == station,
                                onPlay = {
                                    if (currentlyPlayingStation == station) {
                                        onStop()
                                        currentlyPlayingStation = null
                                    } else {
                                        currentlyPlayingStation = station
                                        onPlay(station.url)
                                    }
                                },
                                onRecord = {
                                    if (currentlyRecordingStation == station) {
                                        onStopRecording()
                                        currentlyRecordingStation = null
                                    } else {
                                        currentlyRecordingStation = station
                                        onStartRecording(station.name)
                                    }
                                },
                                onDelete = {
                                    stations = stations.filter { it != station }.toMutableList()
                                    if (currentlyPlayingStation == station) {
                                        currentlyPlayingStation = null
                                        onStop()
                                    }
                                    if (currentlyRecordingStation == station) {
                                        currentlyRecordingStation = null
                                        onStopRecording()
                                    }
                                    onStationsChanged(stations)
                                }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Добавить станцию",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                        
                        OutlinedTextField(
                            value = newStationName,
                            onValueChange = { newStationName = it },
                            label = { Text("Название станции") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        OutlinedTextField(
                            value = newStationUrl,
                            onValueChange = { newStationUrl = it },
                            label = { Text("URL станции") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Button(
                            onClick = { addStation() },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = newStationName.isNotBlank() && newStationUrl.isNotBlank()
                        ) {
                            Text("Добавить")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}
