package com.qasimtechlab.merisuno

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private val requestCameraCode = 410
    private val prefsName = "meri_suno_settings"
    private val apiKeyPref = "gemini_api_key"

    private lateinit var previewView: PreviewView
    private lateinit var apiKeyInput: EditText
    private lateinit var statusText: TextView
    private lateinit var resultText: TextView
    private lateinit var analyzeButton: Button
    private lateinit var listenButton: Button

    private var imageCapture: ImageCapture? = null
    private var mediaPlayer: MediaPlayer? = null
    private var lastAnalysis = ""

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .callTimeout(100, TimeUnit.SECONDS)
            .build()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(245, 248, 248)
        window.navigationBarColor = Color.rgb(245, 248, 248)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        buildScreen()
        apiKeyInput.setText(getSavedApiKey())
        updateKeyStatus()
        requestCameraIfNeeded()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(245, 248, 248))
            isFillViewport = true
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(18), dp(18), dp(28))
        }
        scroll.addView(page, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val title = text("میری سنو", 34f, DARK, true).apply {
            gravity = Gravity.CENTER
        }
        page.addView(title, matchWrap())
        page.addView(text("اشاروں کو سمجھیں، بات آسان بنائیں", 17f, MUTED).apply {
            gravity = Gravity.CENTER
        }, margins(top = 3, bottom = 16))

        val intro = card()
        intro.addView(text("السلام علیکم!", 21f, DARK, true))
        intro.addView(text(
            "کیمرے کے سامنے اشارہ کریں۔ تصویر لے کر AI سے پوچھیں کہ شاید اس کا کیا مطلب ہے۔",
            17f, DARK
        ), margins(top = 8))
        intro.addView(text(
            "یہ پہلا آزمائشی ورژن ہے۔ ابھی یہ مکمل پاکستانی اشاروں کی زبان کا مترجم نہیں۔",
            14f, WARNING
        ), margins(top = 8))
        page.addView(intro, fullMargins(bottom = 14))

        val keyCard = card()
        keyCard.addView(text("1۔ اپنی Gemini API Key لگائیں", 20f, DARK, true))
        apiKeyInput = EditText(this).apply {
            textSize = 16f
            hint = "Gemini API Key یہاں پیسٹ کریں"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            textDirection = View.TEXT_DIRECTION_LTR
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(Color.rgb(246, 249, 249), 12)
        }
        keyCard.addView(apiKeyInput, margins(top = 10))
        val saveKeyButton = makeButton("Key محفوظ کریں", TEAL) {
            saveApiKey()
        }
        keyCard.addView(saveKeyButton, fullMargins(top = 10))
        val keyHelp = makeButton("مفت API Key حاصل کریں", NAVY) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://aistudio.google.com/app/apikey")))
            } catch (_: Exception) {
                showToast("لنک نہیں کھل سکا۔")
            }
        }
        keyCard.addView(keyHelp, fullMargins(top = 8))
        val keyStatus = text("", 14f, MUTED)
        keyCard.addView(keyStatus, margins(top = 8))
        page.addView(keyCard, fullMargins(bottom = 14))
        keyStatus.tag = "key_status"

        val cameraCard = card()
        cameraCard.addView(text("2۔ کیمرے کے سامنے اشارہ کریں", 20f, DARK, true))
        cameraCard.addView(text(
            "دونوں ہاتھ اور چہرہ واضح نظر آنے دیں۔ بہتر روشنی میں کھڑے ہوں۔",
            15f, MUTED
        ), margins(top = 5, bottom = 10))

        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            setBackgroundColor(Color.BLACK)
            contentDescription = "اشارہ دکھانے کے لیے کیمرہ"
        }
        cameraCard.addView(previewView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(270)
        ))
        page.addView(cameraCard, fullMargins(bottom = 14))

        statusText = text("کیمرہ تیار کیا جا رہا ہے…", 16f, TEAL, true).apply {
            gravity = Gravity.CENTER
        }
        page.addView(statusText, fullMargins(bottom = 10))

        analyzeButton = makeButton("اشارہ سمجھیں", TEAL) {
            captureAndAnalyze()
        }
        page.addView(analyzeButton, fullMargins(bottom = 10))

        val privacy = text(
            "آپ کے بٹن دبانے پر صرف ایک تصویر Gemini کو بھیجی جائے گی۔ مسلسل ویڈیو نہیں بھیجی جاتی۔",
            13f, MUTED
        ).apply { gravity = Gravity.CENTER }
        page.addView(privacy, fullMargins(bottom = 14))

        val resultCard = card()
        resultCard.addView(text("3۔ AI نے کیا سمجھا؟", 21f, DARK, true))
        resultText = text(
            "نتیجہ یہاں آئے گا۔ ابھی یہ صرف ایک تصویر دیکھ کر اندازہ لگاتا ہے۔",
            18f, DARK
        )
        resultText.setTextIsSelectable(true)
        resultCard.addView(resultText, margins(top = 10))
        listenButton = makeButton("AI کی آواز میں سنیں", NAVY) {
            if (lastAnalysis.isBlank()) {
                showToast("پہلے اشارے کی تصویر لیں۔")
            } else {
                speakWithGemini(lastAnalysis)
            }
        }
        listenButton.isEnabled = false
        listenButton.alpha = 0.55f
        resultCard.addView(listenButton, fullMargins(top = 12))
        page.addView(resultCard, fullMargins(bottom = 14))

        val footer = text("Made By Qasim Mirza", 13f, MUTED).apply {
            gravity = Gravity.CENTER
        }
        page.addView(footer, fullMargins(top = 2))

        setContentView(scroll)
    }

    private fun requestCameraIfNeeded() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.CAMERA), requestCameraCode
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == requestCameraCode) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera()
            } else {
                setStatus("کیمرہ چلانے کے لیے اجازت ضروری ہے۔")
            }
        }
    }

    private fun startCamera() {
        setStatus("کیمرہ کھولا جا رہا ہے…")
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                provider.unbindAll()
                provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    capture
                )
                imageCapture = capture
                setStatus("کیمرہ تیار ہے۔ اشارہ دکھائیں۔")
            } catch (error: Exception) {
                setStatus("کیمرہ شروع نہیں ہو سکا: ${error.localizedMessage ?: "نامعلوم خرابی"}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun saveApiKey() {
        val key = apiKeyInput.text.toString().trim()
        if (key.length < 20) {
            showToast("براہِ کرم درست Gemini API Key لگائیں۔")
            return
        }
        getSharedPreferences(prefsName, MODE_PRIVATE)
            .edit()
            .putString(apiKeyPref, key)
            .apply()
        (findViewWithTag("key_status") as? TextView)?.text =
            "آپ کی Key اس فون میں محفوظ ہو گئی ہے۔"
        hideKeyboard()
        showToast("API Key محفوظ ہو گئی۔")
    }

    private fun getSavedApiKey(): String =
        getSharedPreferences(prefsName, MODE_PRIVATE)
            .getString(apiKeyPref, "") ?: ""

    private fun updateKeyStatus() {
        val status = findViewWithTag("key_status") as? TextView
        status?.text = if (getSavedApiKey().isNotBlank()) {
            "API Key اس فون میں محفوظ ہے۔"
        } else {
            "پہلے اپنی API Key محفوظ کریں۔"
        }
    }

    private fun captureAndAnalyze() {
        val key = getSavedApiKey()
        if (key.isBlank()) {
            showToast("پہلے Gemini API Key محفوظ کریں۔")
            apiKeyInput.requestFocus()
            return
        }
        val capture = imageCapture
        if (capture == null) {
            showToast("کیمرہ ابھی تیار نہیں۔")
            requestCameraIfNeeded()
            return
        }

        analyzeButton.isEnabled = false
        analyzeButton.text = "تصویر لی جا رہی ہے…"
        setStatus("تصویر لی جا رہی ہے…")
        val photoFile = File(cacheDir, "meri-suno-frame.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(photoFile).build()

        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    analyzeButton.text = "AI اشارہ سمجھ رہی ہے…"
                    setStatus("AI تصویر دیکھ رہی ہے۔ تھوڑا انتظار کریں۔")
                    analyzeWithGemini(photoFile, key)
                }

                override fun onError(exception: ImageCaptureException) {
                    analyzeButton.isEnabled = true
                    analyzeButton.text = "اشارہ سمجھیں"
                    setStatus("تصویر نہیں لی جا سکی۔ دوبارہ کوشش کریں۔")
                }
            }
        )
    }

    private fun analyzeWithGemini(photoFile: File, apiKey: String) {
        Thread {
            try {
                val imageBytes = makeSmallJpeg(photoFile)
                val base64Image = Base64.encodeToString(imageBytes, Base64.NO_WRAP)

                val prompt = """
                    You are an accessibility assistant for a Pakistani user.
                    Inspect this ONE still photo. It may show a person attempting Pakistan Sign Language (PSL).
                    IMPORTANT: A still photo cannot show motion, timing, grammar or full context. Do NOT pretend
                    that you have decoded a complete sign or sentence. Do NOT invent a meaning.
                    In simple Urdu script, explain only what is visually observable. If you cannot confidently
                    identify a recognized sign from this single frame, say clearly:
                    "صرف ایک تصویر سے اشارے کا مطلب یقین سے معلوم نہیں ہو سکا۔ براہِ کرم اشارہ دوبارہ دکھائیں
                    یا کسی PSL جاننے والے سے تصدیق کریں۔"
                    Then give one safe, polite, simple Urdu sentence the user could say to ask the person to
                    repeat or clarify. Do not invent a PSL hand movement. If unsure about a sign, say that a
                    verified sign demonstration is not available.
                    Keep the answer short, kind, and easy for a person with limited reading ability.
                    Use these headings in Urdu:
                    "مجھے کیا نظر آیا؟"
                    "ممکنہ مطلب:"
                    "یقین:"
                    "آپ کیا جواب دے سکتے ہیں؟"
                    "اشارے کے بارے میں:"
                    Confidence must be low, medium, or high, and explain that high confidence is not a guarantee.
                """.trimIndent()

                val parts = JSONArray()
                    .put(JSONObject().put("text", prompt))
                    .put(JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", "image/jpeg")
                            .put("data", base64Image)
                    ))
                val body = JSONObject()
                    .put("contents", JSONArray().put(
                        JSONObject().put("parts", parts)
                    ))
                    .put("generationConfig", JSONObject().put("temperature", 0.2))

                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent")
                    .addHeader("x-goog-api-key", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = try {
                            JSONObject(raw).optJSONObject("error")?.optString("message")
                        } catch (_: Exception) { null }
                        throw Exception(message?.takeIf { it.isNotBlank() }
                            ?: "Gemini API error (${response.code})")
                    }
                    val output = extractGeminiText(JSONObject(raw))
                    if (output.isBlank()) throw Exception("AI سے جواب موصول نہیں ہوا۔")
                    runOnUiThread {
                        lastAnalysis = output
                        resultText.text = output
                        listenButton.isEnabled = true
                        listenButton.alpha = 1f
                        analyzeButton.isEnabled = true
                        analyzeButton.text = "دوبارہ اشارہ سمجھیں"
                        setStatus("AI کا جواب آ گیا۔ اسے غور سے پڑھیں یا سنیں۔")
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    analyzeButton.isEnabled = true
                    analyzeButton.text = "دوبارہ کوشش کریں"
                    setStatus("خرابی: ${error.localizedMessage ?: "انٹرنیٹ یا API Key چیک کریں۔"}")
                }
            } finally {
                photoFile.delete()
            }
        }.start()
    }

    private fun makeSmallJpeg(file: File): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1200) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, options)
            ?: throw Exception("تصویر نہیں کھل سکی۔")
        val outputBitmap: Bitmap = bitmap
        val stream = ByteArrayOutputStream()
        outputBitmap.compress(Bitmap.CompressFormat.JPEG, 78, stream)
        if (outputBitmap !== bitmap) outputBitmap.recycle()
        bitmap.recycle()
        return stream.toByteArray()
    }

    private fun extractGeminiText(root: JSONObject): String {
        val candidates = root.optJSONArray("candidates")
            ?: throw Exception("AI جواب نہیں دے سکی۔")
        val candidate = candidates.optJSONObject(0)
            ?: throw Exception("AI کا جواب خالی ہے۔")
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
            ?: throw Exception("AI کے جواب میں متن نہیں ملا۔")
        val result = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val text = part.optString("text")
            if (text.isNotBlank()) {
                if (result.isNotEmpty()) result.append("\n")
                result.append(text)
            }
        }
        return result.toString().trim()
    }

    private fun speakWithGemini(textToSpeak: String) {
        val key = getSavedApiKey()
        if (key.isBlank()) {
            showToast("پہلے Gemini API Key محفوظ کریں۔")
            return
        }
        listenButton.isEnabled = false
        listenButton.text = "آواز بن رہی ہے…"
        setStatus("Gemini کی قدرتی آواز تیار ہو رہی ہے…")

        Thread {
            try {
                val spokenText = textToSpeak.take(1800)
                val textPart = JSONObject()
                    .put("type", "text")
                    .put("text", spokenText)
                    .put("annotations", JSONArray().put(
                        JSONObject()
                            .put("type", "speech_metadata")
                            .put("style", "Speak this Urdu text clearly, naturally, warmly and at a moderate pace. Read the exact text without adding words.")
                    ))
                val inputTurn = JSONObject()
                    .put("type", "user_input")
                    .put("content", JSONArray().put(textPart))
                val body = JSONObject()
                    .put("model", "gemini-3.8-flash-tts")
                    .put("input", JSONArray().put(inputTurn))
                    .put("response_format", JSONObject().put("type", "audio"))
                    .put("generation_config", JSONObject().put(
                        "speech_config",
                        JSONArray().put(JSONObject().put("voice", "Kore"))
                    ))

                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/interactions")
                    .addHeader("x-goog-api-key", key)
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = try {
                            JSONObject(raw).optJSONObject("error")?.optString("message")
                        } catch (_: Exception) { null }
                        throw Exception(message?.takeIf { it.isNotBlank() }
                            ?: "Gemini Voice error (${response.code})")
                    }

                    val steps = JSONObject(raw).optJSONArray("steps")
                        ?: throw Exception("Gemini ke jawab mein audio steps nahi mile.")
                    var audioBase64: String? = null
                    for (stepIndex in 0 until steps.length()) {
                        val step = steps.optJSONObject(stepIndex) ?: continue
                        if (step.optString("type") != "model_output") continue
                        val content = step.optJSONArray("content") ?: continue
                        for (contentIndex in 0 until content.length()) {
                            val item = content.optJSONObject(contentIndex) ?: continue
                            if (item.optString("type") == "audio") {
                                val data = item.optString("data")
                                if (data.isNotBlank()) {
                                    audioBase64 = data
                                    break
                                }
                            }
                        }
                        if (!audioBase64.isNullOrBlank()) break
                    }

                    val audioBytes = Base64.decode(
                        audioBase64 ?: throw Exception("Gemini ne audio generate nahi ki. Dobara koshish karein."),
                        Base64.DEFAULT
                    )
                    val audioFile = File(cacheDir, "meri-suno-voice.wav")
                    audioFile.writeBytes(audioBytes)
                    runOnUiThread {
                        playAudioFile(audioFile)
                        listenButton.isEnabled = true
                        listenButton.text = "AI کی آواز دوبارہ سنیں"
                        setStatus("Gemini کی آواز چل رہی ہے۔")
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    listenButton.isEnabled = true
                    listenButton.text = "دوبارہ سنیں"
                    setStatus("آواز نہیں بن سکی: ${error.localizedMessage ?: "دوبارہ کوشش کریں۔"}")
                }
            }
        }.start()
    }

    private fun playAudioFile(file: File) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { it.start() }
                setOnCompletionListener {
                    it.release()
                    if (mediaPlayer === it) mediaPlayer = null
                    setStatus("آواز مکمل ہو گئی۔")
                }
                setOnErrorListener { player, _, _ ->
                    player.release()
                    mediaPlayer = null
                    setStatus("آواز چلانے میں مسئلہ آیا۔")
                    true
                }
                prepareAsync()
            }
        } catch (_: Exception) {
            setStatus("آواز فائل نہیں چل سکی۔")
        }
    }

    private fun setStatus(message: String) {
        if (::statusText.isInitialized) statusText.text = message
    }

    private fun hideKeyboard() {
        try {
            val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            manager.hideSoftInputFromWindow(apiKeyInput.windowToken, 0)
            apiKeyInput.clearFocus()
        } catch (_: Exception) { }
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded(Color.WHITE, 18)
        elevation = dp(2).toFloat()
    }

    private fun text(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        gravity = Gravity.RIGHT
        textDirection = View.TEXT_DIRECTION_RTL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setLineSpacing(dp(3).toFloat(), 1.08f)
    }

    private fun makeButton(
        label: String,
        color: Int,
        action: () -> Unit
    ): Button = Button(this).apply {
        text = label
        textSize = 18f
        isAllCaps = false
        setTextColor(Color.WHITE)
        minHeight = dp(58)
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = rounded(color, 14)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun margins(top: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

    private fun fullMargins(top: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams =
        margins(top, bottom).apply {
            leftMargin = dp(0)
            rightMargin = dp(0)
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun findViewWithTag(tagValue: String): View? {
        val root = (findViewById<ViewGroup>(android.R.id.content)?.getChildAt(0))
            ?: return null
        return findTagged(root, tagValue)
    }

    private fun findTagged(view: View, tagValue: String): View? {
        if (view.tag == tagValue) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findTagged(view.getChildAt(i), tagValue)
                if (found != null) return found
            }
        }
        return null
    }

    override fun onDestroy() {
        mediaPlayer?.release()
        mediaPlayer = null
        super.onDestroy()
    }

    companion object {
        private const val DARK = 0xFF17343A.toInt()
        private const val MUTED = 0xFF60777A.toInt()
        private const val TEAL = 0xFF087F78.toInt()
        private const val NAVY = 0xFF244B66.toInt()
        private const val WARNING = 0xFF9A5B19.toInt()
    }
}
