package com.example.myappcloner

import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import top.niunaijun.blackbox.BlackBoxCore
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var appListView: ListView
    private var installedPackages = listOf<Pair<String, String>>()
    private var pendingImageStatusView: TextView? = null
    private var tempSelectedImagePath: String = ""

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val savedFile = copyUriToInternalFile(uri)
            if (savedFile != null) {
                tempSelectedImagePath = savedFile.absolutePath
                pendingImageStatusView?.text = "Selected: ${savedFile.name}"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.tvStatus)
        appListView = findViewById(R.id.lvApps)

        findViewById<Button>(R.id.btnCloneUber).setOnClickListener {
            cloneAndLaunch("com.ubercab", "Uber")
        }
        findViewById<Button>(R.id.btnCloneZomato).setOnClickListener {
            cloneAndLaunch("com.application.zomato", "Zomato")
        }
        findViewById<Button>(R.id.btnCloneOla).setOnClickListener {
            cloneAndLaunch("com.olacabs.customer", "Ola")
        }
        findViewById<Button>(R.id.btnFakeCamera).setOnClickListener {
            showFakeCameraDialog()
        }

        loadUserApps()
    }

    private fun loadUserApps() {
        val pm = packageManager
        val apps = pm.getInstalledApplications(0)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != packageName }
            .map { pm.getApplicationLabel(it).toString() to it.packageName }
            .sortedBy { it.first.lowercase() }

        installedPackages = apps
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_2,
            android.R.id.text1,
            apps.map { "${it.first} (${it.second})" }
        )
        appListView.adapter = adapter
        appListView.setOnItemClickListener { _, _, position, _ ->
            val (label, pkg) = installedPackages[position]
            cloneAndLaunch(pkg, label)
        }
    }

    private fun cloneAndLaunch(pkgName: String, label: String) {
        statusText.text = "Cloning $label..."
        Thread {
            try {
                val core = BlackBoxCore.get()
                if (!core.isInstalled(pkgName, 0)) {
                    val result = core.installPackageAsUser(pkgName, 0)
                    if (!result.success) {
                        runOnUiThread {
                            statusText.text = "Failed: $label phone me installed nahi hai ya error: ${result.msg}"
                        }
                        return@Thread
                    }
                }
                runOnUiThread {
                    statusText.text = "Launching Cloned $label..."
                    core.launchApk(pkgName, 0)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    statusText.text = "Error: ${e.message}"
                }
            }
        }.start()
    }

    private fun showFakeCameraDialog() {
        val current = FakeCameraConfig.load(this)
        tempSelectedImagePath = current.imagePath

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }

        val info = TextView(this).apply {
            text = "Allows selecting a picture from the gallery to use instead of the real live camera picture when pressing the shutter button.\n\nOnly works with apps accepting JPEG images."
            textSize = 13f
            setPadding(0, 0, 0, 24)
        }

        val cbEnabled = CheckBox(this).apply {
            text = "Enabled"
            isChecked = current.enabled
        }

        val cbOriginal = CheckBox(this).apply {
            text = "Use original image file"
            isChecked = current.useOriginalFile
        }

        val rotationLabel = TextView(this).apply {
            text = "Rotation"
            setPadding(0, 16, 0, 4)
        }
        val rotationOptions = arrayOf("No change", "90°", "180°", "270°")
        val rotationValues = arrayOf(0, 90, 180, 270)
        val spinnerRotation = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, rotationOptions)
            setSelection(rotationValues.indexOf(current.rotationDegrees).coerceAtLeast(0))
        }

        val cbFlip = CheckBox(this).apply {
            text = "Flip horizontally"
            isChecked = current.flipHorizontally
        }

        val cbResize = CheckBox(this).apply {
            text = "Resize picture"
            isChecked = current.resizePicture
        }

        val tvPhoto = TextView(this).apply {
            text = if (current.imagePath.isNotEmpty()) "Photo: ${File(current.imagePath).name}" else "No gallery photo selected"
            setPadding(0, 16, 0, 8)
        }
        pendingImageStatusView = tvPhoto

        val btnPickPhoto = Button(this).apply {
            text = "Select Picture from Gallery"
            setOnClickListener { pickImageLauncher.launch("image/*") }
        }

        container.addView(info)
        container.addView(cbEnabled)
        container.addView(cbOriginal)
        container.addView(rotationLabel)
        container.addView(spinnerRotation)
        container.addView(cbFlip)
        container.addView(cbResize)
        container.addView(tvPhoto)
        container.addView(btnPickPhoto)

        val scrollView = ScrollView(this).apply { addView(container) }

        AlertDialog.Builder(this)
            .setTitle("Fake camera")
            .setView(scrollView)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("OK") { _, _ ->
                val updated = FakeCameraSettings(
                    enabled = cbEnabled.isChecked,
                    useOriginalFile = cbOriginal.isChecked,
                    rotationDegrees = rotationValues[spinnerRotation.selectedItemPosition],
                    flipHorizontally = cbFlip.isChecked,
                    resizePicture = cbResize.isChecked,
                    imagePath = tempSelectedImagePath
                )
                FakeCameraConfig.save(this, updated)
                statusText.text = if (updated.enabled) "Fake Camera: ENABLED" else "Fake Camera: DISABLED"
            }
            .show()
    }

    private fun copyUriToInternalFile(uri: Uri): File? {
        return try {
            val destFile = File(filesDir, "fake_cam_target.jpg")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            destFile
        } catch (e: Exception) {
            null
        }
    }
}

