package com.frankdavila.laserarenaar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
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
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    companion object {
        private const val CAMERA_REQUEST = 410
        private const val PORT = 47777
        private const val SERVICE_TYPE = "_laserarena._tcp."
        private const val SERVICE_NAME = "LASER-ARENA"
        private const val MAX_CLIENTS = 7
        private const val WHITE = 0xFFF4F7FA.toInt()
        private const val MUTED = 0xFFB7C4CE.toInt()
        private const val CYAN = 0xFF36D9E8.toInt()
        private const val GREEN = 0xFF45E08A.toInt()
        private const val RED = 0xFFFF5964.toInt()
        private const val PANEL = 0xE91A2632.toInt()
    }

    private data class Weapon(val name:String,val damage:Int,val capacity:Int)
    private val weapons = listOf(Weapon("PISTOLA",12,17),Weapon("RIFLE",8,30),Weapon("ESCOPETA",28,6))
    private val executor = Executors.newCachedThreadPool()
    private val clients = CopyOnWriteArrayList<Socket>()
    @Volatile private var server: ServerSocket? = null
    @Volatile private var client: Socket? = null
    @Volatile private var running = true
    private lateinit var status:TextView
    private lateinit var hostAddress:TextView
    private lateinit var ammoView:TextView
    private lateinit var healthView:TextView
    private lateinit var healthBar:ProgressBar
    private lateinit var weaponPicker:Spinner
    private lateinit var aimButton:Button
    private var ammo = weapons[0].capacity
    private var selectedWeapon = 0
    private var aiming = false
    private var health = 100
    private var nsd:NsdManager? = null
    private var registration:NsdManager.RegistrationListener? = null
    private var discovery:NsdManager.DiscoveryListener? = null

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        nsd = getSystemService(Context.NSD_SERVICE) as NsdManager
        buildUi()
        if (hasCamera()) startCamera() else ActivityCompat.requestPermissions(this,arrayOf(Manifest.permission.CAMERA),CAMERA_REQUEST)
        startDiscovery()
    }

    private fun buildUi() {
        val root=FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val preview=PreviewView(this).apply { scaleType=PreviewView.ScaleType.FILL_CENTER }
        root.addView(preview,FrameLayout.LayoutParams(-1,-1))
        root.addView(TargetOverlay(this),FrameLayout.LayoutParams(-1,-1))

        val top=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setPadding(dp(10),dp(7),dp(10),dp(7)); background=panel()
        }
        val line=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        line.addView(label("LASER ARENA  /  AR",WHITE,17f,true),LinearLayout.LayoutParams(0,-2,1f))
        val modes=Spinner(this).apply {
            adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,
                listOf("ENTRENAMIENTO","COOPERATIVO VS OBJETOS","TODOS CONTRA TODOS","AZUL VS ROJO"))
        }
        line.addView(modes,LinearLayout.LayoutParams(0,dp(42),1.5f))
        val life=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.END }
        healthView=label("VIDA 100 / 100",GREEN,12f,true)
        healthBar=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply {
            max=100;progress=100;progressTintList=android.content.res.ColorStateList.valueOf(GREEN)
        }
        life.addView(healthView);life.addView(healthBar,LinearLayout.LayoutParams(dp(145),dp(8)))
        line.addView(life)
        top.addView(line)
        val net=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
        hostAddress=label("IP local: ${localIp()}  ·  Puerto $PORT",CYAN,11f)
        net.addView(hostAddress,LinearLayout.LayoutParams(0,-2,1f))
        net.addView(button("CREAR PARTIDA"){startHost()},LinearLayout.LayoutParams(dp(125),dp(40)))
        val ip=EditText(this).apply {
            hint="IP manual (opcional)";setSingleLine(true);textSize=12f;setTextColor(WHITE);setHintTextColor(MUTED)
            setPadding(dp(7),0,dp(7),0);setBackgroundColor(0xFF263746.toInt())
        }
        net.addView(ip,LinearLayout.LayoutParams(dp(155),dp(40)).apply{leftMargin=dp(5)})
        net.addView(button("UNIRME"){ if(ip.text.isNullOrBlank()) show("Buscando anfitrión en la red…") else join(ip.text.toString().trim(),PORT) },
            LinearLayout.LayoutParams(dp(90),dp(40)).apply{leftMargin=dp(5)})
        top.addView(net)
        status=label("Listo · Conecta todos los teléfonos a la misma Wi-Fi",WHITE,11f)
        status.gravity=Gravity.CENTER
        top.addView(status,LinearLayout.LayoutParams(-1,dp(22)))
        val tp=FrameLayout.LayoutParams(-1,-2,Gravity.TOP).apply{setMargins(dp(8),dp(8),dp(8),0)}
        root.addView(top,tp)

        val left=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;background=panel();setPadding(dp(9),dp(8),dp(9),dp(8))}
        left.addView(label("PARTIDA",MUTED,10f));left.addView(label("8 JUGADORES MÁX.",WHITE,13f,true))
        root.addView(left,FrameLayout.LayoutParams(dp(130),dp(65),Gravity.START or Gravity.CENTER_VERTICAL).apply{leftMargin=dp(10)})

        val right=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;background=panel();setPadding(dp(9),dp(8),dp(9),dp(8))}
        right.addView(label("MUNICIÓN",MUTED,10f))
        ammoView=label("${ammo} / ${weapons[0].capacity}",WHITE,21f,true);right.addView(ammoView)
        root.addView(right,FrameLayout.LayoutParams(dp(115),dp(65),Gravity.END or Gravity.CENTER_VERTICAL).apply{rightMargin=dp(10)})

        val bottom=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;background=panel();setPadding(dp(9),dp(7),dp(9),dp(7))}
        val weaponCol=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        weaponCol.addView(label("ARMAMENTO",MUTED,10f))
        weaponPicker=Spinner(this).apply {
            adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,weapons.map{"${it.name} · DAÑO ${it.damage}"})
            onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
                override fun onNothingSelected(p:AdapterView<*>?){}
                override fun onItemSelected(p:AdapterView<*>?,v:View?,position:Int,id:Long){selectedWeapon=position;ammo=weapons[position].capacity;refreshAmmo()}
            }
        }
        weaponCol.addView(weaponPicker,LinearLayout.LayoutParams(dp(185),dp(43)))
        bottom.addView(weaponCol,LinearLayout.LayoutParams(0,-2,1f))
        aimButton=action("APUNTAR",CYAN){aiming=!aiming;aimButton.text=if(aiming)"DEJAR DE APUNTAR" else "APUNTAR";show(if(aiming)"Apuntado activado · esperando objetivo validado" else "Apuntado desactivado")}
        bottom.addView(aimButton,LinearLayout.LayoutParams(0,dp(58),1f).apply{leftMargin=dp(5);rightMargin=dp(5)})
        bottom.addView(action("DISPARAR",RED){fire()},LinearLayout.LayoutParams(0,dp(58),1f))
        root.addView(bottom,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM).apply{setMargins(dp(8),0,dp(8),dp(8))})
        setContentView(root)
    }

    private fun fire(){
        if(ammo<=0){show("Cargador vacío");return}
        ammo--;refreshAmmo()
        val w=weapons[selectedWeapon]
        send("SHOT:${w.name}:${w.damage}")
        show("Disparo emitido · daño no aplicado: falta validar un objetivo")
    }
    private fun refreshAmmo(){if(::ammoView.isInitialized)ammoView.text="$ammo / ${weapons[selectedWeapon].capacity}"}
    private fun hasCamera()=ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED
    private fun startCamera(){
        val pv=findPreview(findViewById(android.R.id.content))?:return
        val future=ProcessCameraProvider.getInstance(this)
        future.addListener({try{val p=future.get();val preview=Preview.Builder().build().also{it.surfaceProvider=pv.surfaceProvider};p.unbindAll();p.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,preview)}catch(e:Exception){show("Error cámara: ${e.message}")}},ContextCompat.getMainExecutor(this))
    }
    private fun findPreview(g:ViewGroup):PreviewView?{for(i in 0 until g.childCount){val c=g.getChildAt(i);if(c is PreviewView)return c;if(c is ViewGroup)findPreview(c)?.let{return it}};return null}

    private fun startHost(){
        if(server!=null){show("Anfitrión activo · ${localIp()}:$PORT");return}
        executor.execute{
            try{
                val s=ServerSocket(PORT);server=s
                registerService()
                show("ANFITRIÓN ACTIVO · ${localIp()}:$PORT · Compartir esta dirección")
                runOnUiThread{hostAddress.text="ANFITRIÓN: ${localIp()}:$PORT"}
                while(running&&!s.isClosed){
                    val socket=s.accept()
                    if(clients.size>=MAX_CLIENTS){socket.close();continue}
                    clients.add(socket);executor.execute{handleClient(socket)}
                    show("Jugadores conectados: ${clients.size+1}/8")
                }
            }catch(e:Exception){if(running)show("Error anfitrión: ${e.message}")}
        }
    }
    private fun registerService(){
        val info=NsdServiceInfo().apply{serviceName=SERVICE_NAME;serviceType=SERVICE_TYPE;port=PORT}
        val listener=object:NsdManager.RegistrationListener{
            override fun onServiceRegistered(i:NsdServiceInfo){show("Partida publicada en Wi-Fi · ${localIp()}:$PORT")}
            override fun onRegistrationFailed(i:NsdServiceInfo,e:Int){show("No se pudo anunciar partida (código $e)")}
            override fun onServiceUnregistered(i:NsdServiceInfo){}
            override fun onUnregistrationFailed(i:NsdServiceInfo,e:Int){}
        }
        registration=listener
        try{nsd?.registerService(info,NsdManager.PROTOCOL_DNS_SD,listener)}catch(_:Exception){}
    }
    private fun startDiscovery(){
        val listener=object:NsdManager.DiscoveryListener{
            override fun onDiscoveryStarted(t:String){}
            override fun onServiceFound(info:NsdServiceInfo){
                if(info.serviceType==SERVICE_TYPE||info.serviceType.trimEnd('.')==SERVICE_TYPE.trimEnd('.')){
                    nsd?.resolveService(info,object:NsdManager.ResolveListener{
                        override fun onResolveFailed(i:NsdServiceInfo,e:Int){}
                        override fun onServiceResolved(i:NsdServiceInfo){
                            if(server==null&&client==null&&i.host!=null)join(i.host.hostAddress?:return,i.port)
                        }
                    })
                }
            }
            override fun onServiceLost(i:NsdServiceInfo){}
            override fun onDiscoveryStopped(t:String){}
            override fun onStartDiscoveryFailed(t:String,e:Int){try{nsd?.stopServiceDiscovery(this)}catch(_:Exception){}}
            override fun onStopDiscoveryFailed(t:String,e:Int){}
        }
        discovery=listener
        try{nsd?.discoverServices(SERVICE_TYPE,NsdManager.PROTOCOL_DNS_SD,listener)}catch(_:Exception){}
    }
    private fun join(host:String,port:Int){
        if(client!=null){show("Ya estás conectado");return}
        executor.execute{
            try{
                val s=Socket(host,port);client=s
                val reader=BufferedReader(InputStreamReader(s.getInputStream()))
                val welcome=reader.readLine()
                show("Conectado a $host · ${welcome?: "partida encontrada"}")
                while(running&&!s.isClosed){val line=reader.readLine()?:break;show("Red: $line")}
            }catch(e:Exception){show("No se pudo conectar a $host:$port · ${e.message}")}
        }
    }
    private fun handleClient(s:Socket){
        try{
            val out=PrintWriter(s.getOutputStream(),true);out.println("WELCOME:LASER ARENA")
            val r=BufferedReader(InputStreamReader(s.getInputStream()))
            while(running&&!s.isClosed){val msg=r.readLine()?:break;clients.forEach{other->try{PrintWriter(other.getOutputStream(),true).println("PLAYER:$msg")}catch(_:Exception){}}}
        }catch(_:Exception){}finally{clients.remove(s);try{s.close()}catch(_:Exception){}}
    }
    private fun send(message:String){try{client?.let{PrintWriter(it.getOutputStream(),true).println(message)}}catch(_:Exception){}}
    private fun localIp():String{
        return try{
            Collections.list(NetworkInterface.getNetworkInterfaces()).asSequence()
                .flatMap{Collections.list(it.inetAddresses).asSequence()}
                .firstOrNull{!it.isLoopbackAddress&&it is Inet4Address}?.hostAddress?:"No disponible"
        }catch(_:Exception){"No disponible"}
    }
    private fun show(message:String){runOnUiThread{if(::status.isInitialized)status.text=message}}
    private fun label(t:String,c:Int,s:Float,b:Boolean=false)=TextView(this).apply{text=t;textSize=s;setTextColor(c);if(b)setTypeface(null,1)}
    private fun panel()=android.graphics.drawable.GradientDrawable().apply{setColor(PANEL);cornerRadius=dp(13).toFloat();setStroke(dp(1),0x668FFFFFF)}
    private fun button(t:String,act:()->Unit)=Button(this).apply{text=t;textSize=10f;setOnClickListener{act()}}
    private fun action(t:String,c:Int,act:()->Unit)=Button(this).apply{text=t;textSize=14f;setTextColor(WHITE);setTypeface(null,1);background=android.graphics.drawable.GradientDrawable().apply{setColor(c);cornerRadius=dp(16).toFloat()};setOnClickListener{act()}}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()

    override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){super.onRequestPermissionsResult(r,p,g);if(r==CAMERA_REQUEST&&g.firstOrNull()==PackageManager.PERMISSION_GRANTED)startCamera()else if(r==CAMERA_REQUEST)show("Se necesita permiso de cámara")}
    override fun onDestroy(){
        running=false
        try{server?.close()}catch(_:Exception){}
        try{client?.close()}catch(_:Exception){}
        clients.forEach{try{it.close()}catch(_:Exception){}}
        try{registration?.let{nsd?.unregisterService(it)}}catch(_:Exception){}
        try{discovery?.let{nsd?.stopServiceDiscovery(it)}}catch(_:Exception){}
        executor.shutdownNow();super.onDestroy()
    }
}
