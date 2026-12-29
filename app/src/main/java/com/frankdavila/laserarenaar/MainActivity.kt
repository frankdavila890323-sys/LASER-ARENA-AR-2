package com.frankdavila.laserarenaar

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    companion object {
        private const val CAMERA_REQUEST = 410
        private const val GAME_PORT = 47777
        private const val MAX_CLIENTS = 7
    }

    private lateinit var statusText: TextView
    private lateinit var addressInput: EditText
    private val networkExecutor = Executors.newCachedThreadPool()
    private val clientSockets = CopyOnWriteArrayList<Socket>()
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var clientSocket: Socket? = null
    @Volatile private var running = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildInterface()
        if (hasCameraPermission()) startCamera()
        else ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), CAMERA_REQUEST)
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(8))
            setBackgroundColor(0xFF101820.toInt())
        }
        root.addView(TextView(this).apply {
            text = "LASER ARENA AR"; textSize = 22f; gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt()); setPadding(0, dp(4), 0, dp(8))
        }, LinearLayout.LayoutParams(-1, -2))

        val modes = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Entrenamiento individual", "Equipos: azul vs rojo", "Todos contra todos", "Cooperativo: objetivos"))
        }
        root.addView(modes, LinearLayout.LayoutParams(-1, dp(44)))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(Button(this).apply { text = "CREAR PARTIDA"; setOnClickListener { startHost() } },
            LinearLayout.LayoutParams(0, dp(48), 1f))
        addressInput = EditText(this).apply {
            hint = "IP del anfitrión"; setSingleLine(true); textSize = 14f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFFB0BEC5.toInt())
        }
        row.addView(addressInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        row.addView(Button(this).apply { text = "UNIRME"; setOnClickListener { joinHost() } },
            LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(row, LinearLayout.LayoutParams(-1, -2))

        statusText = TextView(this).apply {
            text = "Sin partida · Puerto $GAME_PORT · Máximo 8 jugadores"
            textSize = 13f; gravity = Gravity.CENTER; setTextColor(0xFFB8C7CE.toInt())
            setPadding(0, dp(5), 0, dp(5))
        }
        root.addView(statusText, LinearLayout.LayoutParams(-1, -2))

        val cameraFrame = FrameLayout(this)
        cameraFrame.addView(PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER },
            FrameLayout.LayoutParams(-1, -1))
        cameraFrame.addView(TargetOverlay(this), FrameLayout.LayoutParams(-1, -1))
        root.addView(cameraFrame, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "Apunta con la cámara · Usa la misma red Wi-Fi/hotspot"
            textSize = 12f; gravity = Gravity.CENTER; setTextColor(0xFFB8C7CE.toInt())
            setPadding(0, dp(8), 0, dp(2))
        }, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun startCamera() {
        val content = findViewById<ViewGroup>(android.R.id.content)
        val previewView = findPreview(content) ?: return
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            } catch (e: Exception) { showStatus("Error de cámara: ${e.localizedMessage}") }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun findPreview(group: ViewGroup): PreviewView? {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child is PreviewView) return child
            if (child is ViewGroup) findPreview(child)?.let { return it }
        }
        return null
    }

    private fun startHost() {
        if (serverSocket != null) { showStatus("Partida ya creada · Puerto $GAME_PORT"); return }
        networkExecutor.execute {
            try {
                val server = ServerSocket(GAME_PORT)
                serverSocket = server
                showStatus("Partida creada · Esperando jugadores · Puerto $GAME_PORT")
                while (running && !server.isClosed) {
                    val socket = server.accept()
                    if (clientSockets.size >= MAX_CLIENTS) { socket.close(); continue }
                    clientSockets.add(socket)
                    networkExecutor.execute { handleHostClient(socket) }
                    showStatus("Anfitrión · ${1 + clientSockets.size}/8 jugadores")
                    broadcast("PLAYER_COUNT:${1 + clientSockets.size}")
                }
            } catch (e: Exception) { if (running) showStatus("Error de red: ${e.localizedMessage}") }
        }
    }

    private fun handleHostClient(socket: Socket) {
        try {
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            PrintWriter(socket.getOutputStream(), true).println("WELCOME:LASER ARENA AR")
            while (running && !socket.isClosed) {
                val line = reader.readLine() ?: break
                if (line == "PING") PrintWriter(socket.getOutputStream(), true).println("PONG")
                else broadcast("PLAYER:$line")
            }
        } catch (_: Exception) {
        } finally {
            clientSockets.remove(socket)
            try { socket.close() } catch (_: Exception) {}
            showStatus("Anfitrión · ${1 + clientSockets.size}/8 jugadores")
        }
    }

    private fun joinHost() {
        val host = addressInput.text.toString().trim()
        if (host.isEmpty()) { showStatus("Escribe la IP local del anfitrión."); return }
        networkExecutor.execute {
            try {
                val socket = Socket(host, GAME_PORT)
                clientSocket = socket
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val welcome = reader.readLine()
                showStatus("Conectado a $host · ${welcome ?: "Partida"}")
                while (running && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    showStatus("Partida: $line")
                }
            } catch (e: Exception) { showStatus("No se pudo conectar a $host:$GAME_PORT · ${e.localizedMessage}") }
        }
    }

    private fun broadcast(message: String) {
        clientSockets.forEach { socket ->
            try { PrintWriter(socket.getOutputStream(), true).println(message) }
            catch (_: Exception) { clientSockets.remove(socket) }
        }
    }

    private fun showStatus(message: String) {
        runOnUiThread { if (::statusText.isInitialized) statusText.text = message }
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_REQUEST && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startCamera()
        else if (requestCode == CAMERA_REQUEST) showStatus("La cámara es necesaria para jugar.")
    }

    override fun onDestroy() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) {}
        try { clientSocket?.close() } catch (_: Exception) {}
        clientSockets.forEach { try { it.close() } catch (_: Exception) {} }
        networkExecutor.shutdownNow()
        super.onDestroy()
    }
}
