package com.example.sistemadecontrol

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private var isUnlocked = false
    private var esAdmin = false
    private lateinit var db: FirebaseFirestore
    private var autoLockTimer: CountDownTimer? = null
    private val arduinoIp = "192.168.0.25"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Inicializar el cliente Firebase Firestore
        db = FirebaseFirestore.getInstance()

        val etPanelSmartLock = findViewById<TextView>(R.id.etpanelsmartlock)
        val etPanelStatus = findViewById<TextView>(R.id.etpanelstatus)
        val etPuerta = findViewById<Button>(R.id.etpuerta)
        val etLogin = findViewById<Button>(R.id.etlogin)
        val etLogout = findViewById<Button>(R.id.etlogout)
        val etTarjetas = findViewById<Button>(R.id.ettarjetas)

        esAdmin = intent.getBooleanExtra("ES_ADMIN", false)
        val sesionIniciada = intent.getBooleanExtra("SESION_INICIADA", false)
        val nombreUsuario = intent.getStringExtra("NOMBRE_USUARIO") ?: ""

        // Manejo de visibilidad de botones y mensaje desplegable de bienvenida al iniciar sesión
        if (sesionIniciada && nombreUsuario.isNotEmpty()) {
            etLogin.visibility = View.GONE
            etLogout.visibility = View.VISIBLE

            // Mensaje desplegable de bienvenida al usuario
            AlertDialog.Builder(this)
                .setTitle("¡Bienvenid@!")
                .setMessage("Hola $nombreUsuario, has iniciado sesión correctamente en SmartLock.")
                .setPositiveButton("Aceptar") { dialog, _ -> dialog.dismiss() }
                .show()
        } else {
            etLogin.visibility = View.VISIBLE
            etLogout.visibility = View.GONE
        }

        // Boton Puerta
        etPuerta.setOnClickListener {
            if (isUnlocked) {
                autoLockTimer?.cancel()
                isUnlocked = false
                etPanelStatus.text = "ESTADO: CERRADO"
                etPanelStatus.setTextColor(resources.getColor(R.color.red, theme))
                etPanelSmartLock.text = "Desbloquear Puerta"
                etPuerta.text = "Desbloquear"
                Toast.makeText(this, "Puerta Bloqueada", Toast.LENGTH_SHORT).show()

                // Enviar comando de bloqueo a Arduino
                enviarComandoArduino("mode/lock")
            } else {
                val builder = AlertDialog.Builder(this)
                builder.setTitle("Desbloquear Puerta")
                builder.setMessage("Ingrese el número de tarjeta registrado:")

                val input = EditText(this)
                input.inputType = InputType.TYPE_CLASS_TEXT
                builder.setView(input)

                builder.setPositiveButton("Desbloquear") { dialog, _ ->
                    val cardNumber = input.text.toString().trim()

                    if (cardNumber.isEmpty()) {
                        Toast.makeText(this, "Debe ingresar un número de tarjeta", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }

                    // Consultar en Firebase Firestore si existe el número de tarjeta en "trabajadores"
                    db.collection("trabajadores").document(cardNumber).get(Source.SERVER)
                        .addOnSuccessListener { documento ->
                            if (documento.exists()) {
                                val nombre = documento.getString("nombre") ?: "Trabajador"
                                val apellido = documento.getString("apellido") ?: ""
                                val cargo = documento.getString("cargo") ?: ""
                                val fechaHoraActual = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())

                                isUnlocked = true
                                etPanelStatus.text = "ESTADO: ABIERTO (10s)"
                                etPanelStatus.setTextColor(resources.getColor(R.color.green, theme))
                                etPanelSmartLock.text = "Bloquear Puerta"
                                etPuerta.text = "Bloquear"
                                Toast.makeText(this, "Puerta Desbloqueada - Bienvenid@ $nombre", Toast.LENGTH_SHORT).show()

                                // Enviar comando de desbloqueo a Arduino
                                enviarComandoArduino("mode/unlock")

                                // Iniciar temporizador de 10 segundos para bloqueo automático
                                iniciarTemporizadorBloqueo(etPanelStatus, etPanelSmartLock, etPuerta)

                                // Registrar ingreso en la colección "historial" de Firebase
                                val registroHistorial = hashMapOf(
                                    "numeroTarjeta" to cardNumber,
                                    "nombre" to nombre,
                                    "apellido" to apellido,
                                    "cargo" to cargo,
                                    "fechaIngreso" to fechaHoraActual,
                                    "timestamp" to Timestamp.now()
                                )

                                db.collection("historial").add(registroHistorial)
                            } else {
                                // Buscar alternativamente en la lista en memoria como fallback
                                val registeredCard = trabajadorActivity.listaTrabajadores.find { it.numeroTarjeta == cardNumber }
                                if (registeredCard != null) {
                                    val fechaHoraActual = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())

                                    isUnlocked = true
                                    etPanelStatus.text = "ESTADO: ABIERTO (10s)"
                                    etPanelStatus.setTextColor(resources.getColor(R.color.green, theme))
                                    etPanelSmartLock.text = "Bloquear Puerta"
                                    etPuerta.text = "Bloquear"
                                    Toast.makeText(this, "Puerta Desbloqueada - Bienvenid@ ${registeredCard.nombre}", Toast.LENGTH_SHORT).show()

                                    // Enviar comando de desbloqueo a Arduino
                                    enviarComandoArduino("mode/unlock")

                                    // Iniciar temporizador de 10 segundos para bloqueo automático
                                    iniciarTemporizadorBloqueo(etPanelStatus, etPanelSmartLock, etPuerta)

                                    // Registrar ingreso en la colección "historial" de Firebase
                                    val registroHistorial = hashMapOf(
                                        "numeroTarjeta" to cardNumber,
                                        "nombre" to registeredCard.nombre,
                                        "apellido" to registeredCard.apellido,
                                        "cargo" to registeredCard.cargo,
                                        "fechaIngreso" to fechaHoraActual,
                                        "timestamp" to Timestamp.now()
                                    )

                                    db.collection("historial").add(registroHistorial)
                                } else {
                                    Toast.makeText(this, "Tarjeta no registrada o inválida en Firebase", Toast.LENGTH_SHORT).show()
                                }
                            }
                            dialog.dismiss()
                        }
                        .addOnFailureListener { error ->
                            Toast.makeText(this, "Error al consultar Firebase: ${error.message}", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                        }
                }
                builder.setNegativeButton("Cancelar") { dialog, _ ->
                    dialog.cancel()
                }
                builder.show()
            }
        }

        // Boton Iniciar Sesión
        etLogin.setOnClickListener {
            val intent = Intent(this, loginActivity::class.java)
            startActivity(intent)
        }

        // Boton Acceso Gestor de Tarjetas (Solo Admin)
        etTarjetas.setOnClickListener {
            if (esAdmin) {
                val intent = Intent(this, tarjetasActivity::class.java).apply {
                    putExtra("ES_ADMIN", true)
                }
                startActivity(intent)
            } else {
                Toast.makeText(this, "Acceso sólo Administrador", Toast.LENGTH_SHORT).show()
            }
        }

        // Boton Cerrar Sesión
        etLogout.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Sesión Cerrada")
                .setMessage("Has cerrado sesión correctamente.")
                .setPositiveButton("Aceptar") { dialog, _ ->
                    dialog.dismiss()
                }
                .show()

            Toast.makeText(this, "Sesión cerrada correctamente", Toast.LENGTH_SHORT).show()

            // Ocultar botón cerrar sesión y mostrar botón iniciar sesión
            etLogin.visibility = View.VISIBLE
            etLogout.visibility = View.GONE
            esAdmin = false
        }
    }

    private fun iniciarTemporizadorBloqueo(etPanelStatus: TextView, etPanelSmartLock: TextView, etPuerta: Button) {
        autoLockTimer?.cancel()

        autoLockTimer = object : CountDownTimer(10000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val segundosRestantes = (millisUntilFinished / 1000) + 1
                if (isUnlocked) {
                    etPanelStatus.text = "ESTADO: ABIERTO (${segundosRestantes}s)"
                }
            }

            override fun onFinish() {
                if (isUnlocked) {
                    isUnlocked = false
                    etPanelStatus.text = "ESTADO: CERRADO"
                    etPanelStatus.setTextColor(resources.getColor(R.color.red, theme))
                    etPanelSmartLock.text = "Desbloquear Puerta"
                    etPuerta.text = "Desbloquear"
                    Toast.makeText(this@MainActivity, "PUERTA BLOQUEADA", Toast.LENGTH_SHORT).show()

                    // Enviar comando de bloqueo automático a Arduino
                    enviarComandoArduino("mode/lock")
                }
            }
        }.start()
    }

    private fun enviarComandoArduino(endpoint: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val url = URL("http://$arduinoIp/$endpoint")
                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 3000
                connection.readTimeout = 3000
                connection.responseCode
                connection.disconnect()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        autoLockTimer?.cancel()
    }
}
