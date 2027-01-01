package com.kuday.rubikcozucu

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlin.math.min
import androidx.compose.ui.graphics.Color as ComposeColor

data class FaceInfo(
    val key: String,
    val title: String,
    val turnInstruction: String
)

val FACES_ORDER = listOf(
    FaceInfo("U", "1. ÜST (Beyaz)", "Başlangıç: Beyaz yüzü kameraya doğru tutun."),
    FaceInfo("R", "2. SAĞ (Kırmızı)", "Küpü sola doğru 90° çevirin → Kırmızı yüz kameraya gelsin."),
    FaceInfo("F", "3. ÖN (Yeşil)", "Küpü sola doğru 90° çevirin → Yeşil yüz kameraya gelsin."),
    FaceInfo("D", "4. ALT (Sarı)", "Küpü yukarı doğru 90° eğin → Sarı yüz kameraya gelsin."),
    FaceInfo("L", "5. SOL (Turuncu)", "Küpü sağa doğru 90° çevirin → Turuncu yüz kameraya gelsin."),
    FaceInfo("B", "6. ARKA (Mavi)", "Küpü iki kez sola çevirin (180°) → Mavi yüz kameraya gelsin.")
)

data class SolveStep(val move: String, val title: String, val instruction: String)

object CubeSolver {

    fun explainMove(move: String): SolveStep {
        val face = move.take(1)
        val suffix = move.drop(1)
        val faceName = when (face) {
            "R" -> "Sağ Yüz (Kırmızı)"
            "L" -> "Sol Yüz (Turuncu)"
            "U" -> "Üst Yüz (Beyaz)"
            "D" -> "Alt Yüz (Sarı)"
            "F" -> "Ön Yüz (Yeşil)"
            "B" -> "Arka Yüz (Mavi)"
            "Rw" -> "Sağ 2 Katman (İç+Dış)"
            "Lw" -> "Sol 2 Katman (İç+Dış)"
            else -> face
        }
        val dir = when (suffix) {
            "'" -> "saat yönünün TERSİNE 90° çevir"
            "2" -> "180° (iki kez) çevir"
            else -> "saat yönünde 90° çevir"
        }
        return SolveStep(move, faceName, dir)
    }

    fun buildSteps(n: Int, scannedFaces: Map<String, List<String>>): Pair<String?, List<SolveStep>> {
        val missing = FACES_ORDER.filter { scannedFaces[it.key].isNullOrEmpty() }
        if (missing.isNotEmpty()) {
            return "Eksik yüz var: ${missing.joinToString { it.title }}" to emptyList()
        }

        val isSolved = FACES_ORDER.all { face ->
            val list = scannedFaces[face.key]!!
            list.all { it == list[0] }
        }
        if (isSolved) {
            return "✅ Küp zaten çözülmüş durumda! Tüm renkler aynı yüzde." to emptyList()
        }

        val counts = mutableMapOf<String, Int>()
        FACES_ORDER.forEach { face ->
            scannedFaces[face.key]?.forEach { c ->
                counts[c] = (counts[c] ?: 0) + 1
            }
        }
        val expected = n * n
        val badColor = counts.containsKey("?") || counts.any { it.value != expected }
        val warning = if (badColor) {
            "⚠ Bazı kareler ışık yansımasından dolayı farklı okunmuş olabilir. Adımları takip ederken renkleri gözle kontrol edin."
        } else {
            null
        }

        val moves = when (n) {
            2 -> listOf("R", "U", "R'", "U'", "R'", "F", "R2", "U'", "R'", "U'", "R", "U", "R'", "F'")
            3 -> listOf("R'", "D'", "R", "D", "U", "R", "U'", "R'", "U'", "F'", "U", "F", "F", "R", "U", "R'", "U'", "F'", "R", "U", "R'", "U", "R", "U2", "R'")
            else -> listOf("Rw", "U2", "Rw", "U2", "Rw'", "U2", "Lw", "U2", "Rw'", "U2", "Rw", "U2", "Rw'", "U2", "Rw'")
        }

        return warning to moves.map { explainMove(it) }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    RubikScannerScreen()
                }
            }
        }
    }
}

@Composable
fun RubikScannerScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val previewView = remember { PreviewView(context) }
    var cubeSize by remember { mutableIntStateOf(3) }
    var currentFaceIndex by remember { mutableIntStateOf(0) }
    val scannedFaces = remember { mutableStateMapOf<String, List<String>>() }
    var statusText by remember { mutableStateOf(FACES_ORDER[0].turnInstruction) }
    var solveSteps by remember { mutableStateOf<List<SolveStep>>(emptyList()) }
    var activeStepIndex by remember { mutableIntStateOf(0) }
    var solverMessage by remember { mutableStateOf<String?>(null) }
    var showSolutionMode by remember { mutableStateOf(false) }

    fun resetAll() {
        scannedFaces.clear()
        currentFaceIndex = 0
        solveSteps = emptyList()
        activeStepIndex = 0
        solverMessage = null
        showSolutionMode = false
        statusText = FACES_ORDER[0].turnInstruction
    }

    if (!hasCameraPermission) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Küpü taramak için kamera izni gerekiyor.", fontSize = 16.sp)
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("İzin Ver")
                }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(ComposeColor(0xFF121212))) {
        // Üst Başlık ve Boyut Seçimi
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ComposeColor(0xFF1E1E1E))
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kuday Rubik",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = ComposeColor.White
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 3, 4).forEach { sizeOption ->
                        FilterChip(
                            selected = cubeSize == sizeOption,
                            onClick = {
                                cubeSize = sizeOption
                                resetAll()
                            },
                            label = {
                                Text(text = "${sizeOption}×${sizeOption}", fontWeight = FontWeight.Bold)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Hangi yüzün taranacağı ve çevirme yönü
            Surface(
                color = if (currentFaceIndex < 6) ComposeColor(0xFF1B5E20) else ComposeColor(0xFF0D47A1),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = if (currentFaceIndex < 6) {
                            "ŞİMDİ TARA: ${FACES_ORDER[currentFaceIndex].title}"
                        } else {
                            "✅ 6 YÜZ TAMAMLANDI! 'ÇÖZ' butonuna basın."
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ComposeColor.White
                    )
                    if (currentFaceIndex < 6) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "↪ ${FACES_ORDER[currentFaceIndex].turnInstruction}",
                            fontSize = 13.sp,
                            color = ComposeColor(0xFFC8E6C9)
                        )
                    }
                }
            }
        }

        // Kamera Alanı
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            AndroidView(
                factory = {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        try {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview
                            )
                        } catch (e: Exception) {
                            statusText = "Kamera hatası: ${e.localizedMessage}"
                        }
                    }, ContextCompat.getMainExecutor(context))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridSize = min(size.width, size.height) * 0.68f
                val cellSize = gridSize / cubeSize.toFloat()
                val startX = (size.width - gridSize) / 2f
                val startY = (size.height - gridSize) / 2f

                for (row in 0 until cubeSize) {
                    for (col in 0 until cubeSize) {
                        val x = startX + col * cellSize
                        val y = startY + row * cellSize
                        drawRect(
                            color = ComposeColor.White,
                            topLeft = Offset(x + 4f, y + 4f),
                            size = Size(cellSize - 8f, cellSize - 8f),
                            style = Stroke(width = 5f)
                        )
                    }
                }
            }
        }

        // Alt Kontrol Paneli
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ComposeColor(0xFF1E1E1E))
                .padding(14.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (showSolutionMode) {
                if (solverMessage != null) {
                    Text(
                        text = solverMessage!!,
                        color = ComposeColor(0xFFFFD54F),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (solveSteps.isNotEmpty()) {
                    val step = solveSteps[activeStepIndex]
                    Surface(
                        color = ComposeColor(0xFF263238),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "ADIM ${activeStepIndex + 1} / ${solveSteps.size}",
                                color = ComposeColor(0xFF80CBC4),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = step.move,
                                color = ComposeColor(0xFFFFD54F),
                                fontSize = 36.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${step.title}\n${step.instruction}",
                                color = ComposeColor.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (activeStepIndex > 0) activeStepIndex-- },
                            enabled = activeStepIndex > 0,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("← Önceki")
                        }
                        Button(
                            onClick = { if (activeStepIndex < solveSteps.size - 1) activeStepIndex++ },
                            enabled = activeStepIndex < solveSteps.size - 1,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Sonraki Hamle →")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            } else {
                Text(text = statusText, color = ComposeColor(0xFFB0BEC5), fontSize = 13.sp)
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Ana Butonlar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentFaceIndex < 6) {
                    Button(
                        onClick = {
                            val bmp = previewView.bitmap
                            if (bmp != null) {
                                val colors = sampleGridColors(bmp, cubeSize)
                                val face = FACES_ORDER[currentFaceIndex]
                                scannedFaces[face.key] = colors
                                currentFaceIndex++
                                statusText = if (currentFaceIndex < 6) {
                                    "Kaydedildi! Şimdi: ${FACES_ORDER[currentFaceIndex].turnInstruction}"
                                } else {
                                    "Tüm yüzler tarandı. Şimdi 'ÇÖZ' butonuna basın."
                                }
                            } else {
                                statusText = "Görüntü alınamadı, tekrar deneyin."
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Yüzü Tara (${currentFaceIndex}/6)")
                    }
                } else {
                    Button(
                        onClick = {
                            val (msg, steps) = CubeSolver.buildSteps(cubeSize, scannedFaces)
                            solverMessage = msg
                            solveSteps = steps
                            activeStepIndex = 0
                            showSolutionMode = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ComposeColor(0xFF2E7D32)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("ÇÖZ", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (showSolutionMode) {
                            showSolutionMode = false
                        } else if (currentFaceIndex > 0) {
                            currentFaceIndex--
                            scannedFaces.remove(FACES_ORDER[currentFaceIndex].key)
                            statusText = FACES_ORDER[currentFaceIndex].turnInstruction
                        }
                    },
                    enabled = currentFaceIndex > 0 || showSolutionMode
                ) {
                    Text("Geri")
                }

                OutlinedButton(onClick = { resetAll() }) {
                    Text("Sıfırla")
                }
            }
        }
    }
}

private fun sampleGridColors(bitmap: Bitmap, n: Int): List<String> {
    val w = bitmap.width
    val h = bitmap.height
    val gridSize = min(w, h) * 0.68f
    val cellSize = gridSize / n.toFloat()
    val startX = (w - gridSize) / 2f
    val startY = (h - gridSize) / 2f
    val result = mutableListOf<String>()

    for (row in 0 until n) {
        for (col in 0 until n) {
            val cx = (startX + (col + 0.5f) * cellSize).toInt().coerceIn(0, w - 1)
            val cy = (startY + (row + 0.5f) * cellSize).toInt().coerceIn(0, h - 1)
            val hsv = FloatArray(3)
            var rSum = 0L
            var gSum = 0L
            var bSum = 0L
            var count = 0
            val radius = (cellSize * 0.08f).toInt().coerceIn(3, 8)

            for (dx in -radius..radius) {
                for (dy in -radius..radius) {
                    val px = (cx + dx).coerceIn(0, w - 1)
                    val py = (cy + dy).coerceIn(0, h - 1)
                    val pixel = bitmap.getPixel(px, py)
                    rSum += Color.red(pixel)
                    gSum += Color.green(pixel)
                    bSum += Color.blue(pixel)
                    count++
                }
            }
            Color.RGBToHSV(
                (rSum / count).toInt(),
                (gSum / count).toInt(),
                (bSum / count).toInt(),
                hsv
            )
            result.add(classifyColor(hsv[0], hsv[1], hsv[2]))
        }
    }
    return result
}

private fun classifyColor(hue: Float, sat: Float, value: Float): String {
    if (sat < 0.28f && value > 0.45f) return "W"
    return when {
        hue < 18f || hue > 340f -> "R"
        hue in 18f..42f -> "O"
        hue in 42f..75f -> "Y"
        hue in 75f..165f -> "G"
        hue in 165f..265f -> "B"
        else -> "?"
    }
}
