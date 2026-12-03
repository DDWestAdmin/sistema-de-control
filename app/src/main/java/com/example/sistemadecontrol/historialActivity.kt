package com.example.sistemadecontrol

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot

class historialActivity : AppCompatActivity() {
    private var esAdmin = false
    private lateinit var db: FirebaseFirestore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_historial)

        esAdmin = intent.getBooleanExtra("ES_ADMIN", false)

        val etHistorial = findViewById<TextView>(R.id.ethistorial)
        val etVolver = findViewById<Button>(R.id.etvolvertarjetas)

        // Inicializar cliente Firebase Firestore
        db = FirebaseFirestore.getInstance()

        etHistorial.text = "Consultando Firebase..."

        // Solicitar a Firestore los registros de la colección "historial" ordenados por timestamp descendente
        db.collection("historial")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documentos ->
                if (!documentos.isEmpty) {
                    mostrarRegistros(documentos, etHistorial)
                } else {
                    // Fallback a consulta sin ordenamiento o a colección "trabajadores" si aún no hay ingresos registrados
                    db.collection("trabajadores").get()
                        .addOnSuccessListener { docsTrabajadores ->
                            mostrarRegistros(docsTrabajadores, etHistorial)
                        }
                        .addOnFailureListener { error ->
                            etHistorial.text = "No existen registros de ingreso en Firebase"
                            Toast.makeText(this, "Error de comunicación con Firestore: ${error.message}", Toast.LENGTH_SHORT).show()
                        }
                }
            }
            .addOnFailureListener { _ ->
                // Fallback secundario si no existe el campo 'timestamp' en algunos documentos antiguos
                db.collection("historial").get()
                    .addOnSuccessListener { documentos ->
                        if (!documentos.isEmpty) {
                            mostrarRegistros(documentos, etHistorial)
                        } else {
                            etHistorial.text = "No existen registros en Firebase"
                        }
                    }
                    .addOnFailureListener { err ->
                        etHistorial.text = "Error al recuperar datos de Firestore: ${err.message}"
                        Toast.makeText(this, "Error de comunicación con Firestore: ${err.message}", Toast.LENGTH_LONG).show()
                    }
            }

        etVolver.setOnClickListener {
            val intent = Intent(this, tarjetasActivity::class.java).apply {
                putExtra("ES_ADMIN", esAdmin)
            }
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            startActivity(intent)
            finish()
        }
    }

    private fun mostrarRegistros(documentos: QuerySnapshot, etHistorial: TextView) {
        val historial = StringBuilder()

        for (documento in documentos) {
            val numeroTarjeta = documento.getString("numeroTarjeta") ?: documento.id
            val nombre = documento.getString("nombre") ?: ""
            val apellido = documento.getString("apellido") ?: ""
            val cargo = documento.getString("cargo") ?: ""
            val fechaIngreso = documento.getString("fechaIngreso") ?: documento.getString("fechaHoraIngreso") ?: "No registrada"

            historial.append("--------------------------------------------------------\n\n")
            historial.append("Número de Tarjeta: $numeroTarjeta\n")
            historial.append("Nombre: $nombre || Apellido: $apellido\n")
            historial.append("Cargo: $cargo\n")
            historial.append("Fecha/Hora de Ingreso: $fechaIngreso\n\n")
            historial.append("--------------------------------------------------------\n\n")
        }

        etHistorial.text = if (historial.isEmpty()) {
            "No existen registros en Firebase"
        } else {
            historial.toString()
        }
    }
}
