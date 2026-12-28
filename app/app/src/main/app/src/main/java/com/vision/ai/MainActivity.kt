package com.vision.ai

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CoreView(context: Context) : View(context) {
    var active = false
    private var angle = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = intArrayOf(Color.CYAN, Color.rgb(61, 123, 255), Color.rgb(163, 92, 255))

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(cx, cy) - 20
        angle += if (active) 6f else 1f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 8f
        for (i in 0..2) {
            val s = r - i * 45
            val dir = if (i == 1) -1 else 1
            paint.color = colors[i]
            for (k in 0..2) {
                canvas.drawArc(cx - s, cy - s, cx + s, cy + s, angle * dir + k * 120, 70f, false, paint)
            }
        }
        paint.style = Paint.Style.FILL
        val pulse = 1f + 0.12f * kotlin.math.sin(angle / 20f)
        canvas.drawCircle(cx, cy, r * 0.25f * pulse, paint)
        postInvalidateOnAnimation()
    }
}

class MainActivity : Activity(), RecognitionListener {
    private lateinit var core: CoreView
    private lateinit var status: TextView
    private lateinit var tts: TextToSpeech
    private var recognizer: SpeechRecognizer? = null
    private var hindi = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(5, 7, 26))
            setPadding(40, 40, 40, 40)
        }
        val title = TextView(this).apply {
            text = "VISION AI"
            textSize = 28f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
        }
        core = CoreView(this)
        status = TextView(this).apply {
            text = "VISION SYSTEM ONLINE"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 20)
        }
        val talk = Button(this).apply {
            text = "Tap and speak"
            setOnClickListener { listen() }
        }
        val lang = Button(this).apply {
            text = "Language: English"
            setOnClickListener {
                hindi = !hindi
                text = if (hindi) "Language: Hindi" else "Language: English"
            }
        }
        root.addView(title)
        root.addView(core, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(status)
        root.addView(talk)
        root.addView(lang)
        setContentView(root)

        tts = TextToSpeech(this) { }
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(this)
        }
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        val r = recognizer ?: return reply("Speech recognition is not available on this phone.")
        tts.stop()
        core.active = true
        status.text = "Listening..."
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (hindi) "hi-IN" else "en-IN")
        r.startListening(intent)
    }

    private fun reply(message: String) {
        status.text = message
        tts.language = Locale.forLanguageTag(if (hindi) "hi-IN" else "en-IN")
        tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "vision")
    }

    private fun handle(command: String) {
        val c = command.lowercase()
        when {
            c.startsWith("open ") -> openApp(c.removePrefix("open ").trim())
            "battery" in c || "बैटरी" in c -> {
                val manager = getSystemService(BATTERY_SERVICE) as BatteryManager
                val level = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                reply(if (hindi) "बैटरी $level प्रतिशत है" else "Battery is $level percent.")
            }
            "time" in c || "टाइम" in c || "समय" in c -> {
                val now = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
                reply(if (hindi) "अभी समय $now है" else "The time is $now.")
            }
            "settings" in c || "सेटिंग" in c -> {
                reply("Opening settings.")
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
            "hello" in c || "vision" in c || "नमस्ते" in c ->
                reply(if (hindi) "नमस्ते। विज़न ऑनलाइन है।" else "Hello. Vision is online. How can I assist you?")
            else -> reply("I heard: $command. I can't do that yet.")
        }
    }

    private fun openApp(name: String) {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(main, 0)
        val match = apps.firstOrNull { it.loadLabel(packageManager).toString().equals(name, true) }
            ?: apps.firstOrNull { it.loadLabel(packageManager).toString().contains(name, true) }
        val intent = match?.let { packageManager.getLaunchIntentForPackage(it.activityInfo.packageName) }
        if (name.isEmpty() || intent == null) {
            reply("I couldn't find that app.")
        } else {
            reply("Opening $name.")
            startActivity(intent)
        }
    }

    override fun onResults(results: Bundle?) {
        core.active = false
        val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        handle(words?.firstOrNull() ?: "")
    }

    override fun onError(error: Int) {
        core.active = false
        status.text = "I didn't catch that (error $error). Tap and try again."
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    override fun onDestroy() {
        recognizer?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
