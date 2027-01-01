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
import cs.min2phase.Search
import kotlin.math.min
import androidx.compose.ui.graphics.Color as ComposeColor

data class FaceInfo(val key: String, val title: String)

val FACES_ORDER = listOf(
    FaceInfo("U", "1. ÜST (Beyaz)"),
    FaceInfo("R", "2. SAĞ (Kırmızı)"),
    FaceInfo("F", "3. ÖN (Yeşil)"),
    FaceInfo("D", "4. ALT (Sarı)"),
    FaceInfo("L", "5. SOL (Turuncu)"),
    FaceInfo("B", "6. ARKA (Mavi)")
)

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
    var cubeSize by remember { mutableIntStateOf(3) } // 2, 3 veya 4
    var currentFaceIndex by remember { mutableIntStateOf(0) }
    val scannedFaces = remember { mutableStateMapOf<String, List<String>>() }
    var statusText by remember { mutableStateOf("Yeşil ön, Beyaz üstte olacak şekilde tutun.") }
    var solutionText by remember { mutableStateOf<String?>(null) }
    var lastColors by remember { mutableStateOf<List<String>>(emptyList()) }

    fun resetAll() {
        scannedFaces.clear()
        currentFaceIndex = 0
        lastColors = emptyList()
        solutionText = null
        statusText = "${cubeSize}×${cubeSize} seçildi. 1. yüzden başlayın."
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
        // Üst Bilgi ve Küp Boyutu Seçimi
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
                        val selected = cubeSize == sizeOption
                        FilterChip(
                            selected = selected,
                            onClick = {
                                cubeSize = sizeOption
                                resetAll()
                            },
                            label = {
                                Text(
                                    text = "${sizeOption}×${sizeOption}",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (currentFaceIndex < 6) {
                    "Göster: ${FACES_ORDER[currentFaceIndex].title}"
                } else {
                    "Tüm yüzler tarandı! (${cubeSize}×${cubeSize})"
                },
                fontSize = 15.sp,
                color = ComposeColor(0xFF4CAF50),
                fontWeight = FontWeight.Medium
            )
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

            // Dinamik N×N Tarama Izgarası (2x2, 3x3, 4x4)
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
            if (lastColors.isNotEmpty()) {
                Text(
                    text = "Son okunan (${cubeSize}×${cubeSize}): ${lastColors.joinToString(" ")}",
                    color = ComposeColor(0xFFB0BEC5),
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            Text(text = statusText, color = ComposeColor.White, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(10.dp))

            if (solutionText != null) {
                Surface(
                    color = ComposeColor(0xFF263238),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (cubeSize == 4) "4×4 TARAMA SONUCU:" else "ÇÖZÜM HAMLELERİ:",
                            fontWeight = FontWeight.Bold,
                            color = ComposeColor(0xFFFFD54F),
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = solutionText!!,
                            color = ComposeColor.White,
                            fontSize = if (cubeSize == 4) 13.sp else 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (currentFaceIndex < 6) {
                            val bmp = previewView.bitmap
                            if (bmp != null) {
                                val colors = sampleGridColors(bmp, cubeSize)
                                lastColors = colors
                                val face = FACES_ORDER[currentFaceIndex]
                                scannedFaces[face.key] = colors
                                statusText = "${face.title} kaydedildi."
                                currentFaceIndex++

                                if (currentFaceIndex == 6) {
                                    solutionText = when (cubeSize) {
                                        3 -> solve3x3(scannedFaces)
                                        2 -> solve2x2(scannedFaces)
                                        else -> format4x4Scan(scannedFaces)
                                    }
                                    statusText = if (solutionText?.startsWith("Hata") == true) {
                                        "Çözüm bulunamadı, renkleri kontrol edin."
                                    } else {
                                        "İşlem tamam!"
                                    }
                                }
                            } else {
                                statusText = "Görüntü alınamadı, tekrar deneyin."
                            }
                        }
                    },
                    enabled = currentFaceIndex < 6,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Yüzü Tara (${currentFaceIndex}/6)")
                }

                OutlinedButton(
                    onClick = {
                        if (currentFaceIndex > 0) {
                            currentFaceIndex--
                            scannedFaces.remove(FACES_ORDER[currentFaceIndex].key)
                            solutionText = null
                            statusText = "${FACES_ORDER[currentFaceIndex].title} geri alındı."
                        }
                    },
                    enabled = currentFaceIndex > 0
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

private fun solve3x3(scannedFaces: Map<String, List<String>>): String {
    return try {
        val colorToFace = mutableMapOf<String, String>()
        for (face in FACES_ORDER) {
            val center = scannedFaces[face.key]?.get(4) ?: return "Hata: Eksik merkez rengi."
            colorToFace[center] = face.key
        }
        val sb = StringBuilder()
        for (face in FACES_ORDER) {
            val colors = scannedFaces[face.key] ?: return "Hata: ${face.title} eksik."
            for (c in colors) {
                val mapped = colorToFace[c] ?: return "Hata: Geçersiz veya çakışan renk ($c)."
                sb.append(mapped)
            }
        }
        val solution = Search().solution(sb.toString(), 21, 100000000, 0, 0)
        if (solution.startsWith("Error")) "Hata: $solution (Renkleri tekrar kontrol edin)" else solution.trim()
    } catch (e: Exception) {
        "Hata: ${e.localizedMessage}"
    }
}

private fun solve2x2(scannedFaces: Map<String, List<String>>): String {
    return try {
        val fixedMap = mapOf(
            "W" to "U", "R" to "R", "G" to "F",
            "Y" to "D", "O" to "L", "B" to "B"
        )
        val sb = StringBuilder()
        for (face in FACES_ORDER) {
            val c = scannedFaces[face.key] ?: return "Hata: ${face.title} eksik."
            val f = face.key
            val c0 = fixedMap[c[0]] ?: return "Hata: Geçersiz renk (${c[0]})"
            val c1 = fixedMap[c[1]] ?: return "Hata: Geçersiz renk (${c[1]})"
            val c2 = fixedMap[c[2]] ?: return "Hata: Geçersiz renk (${c[2]})"
            val c3 = fixedMap[c[3]] ?: return "Hata: Geçersiz renk (${c[3]})"
            sb.append(c0).append(f).append(c1)
            sb.append(f).append(f).append(f)
            sb.append(c2).append(f).append(c3)
        }
        val solution = Search().solution(sb.toString(), 14, 100000000, 0, 0)
        if (solution.startsWith("Error")) "Hata: $solution (2×2 renklerini ve tutuş yönünü kontrol edin)" else solution.trim()
    } catch (e: Exception) {
        "Hata: ${e.localizedMessage}"
    }
}

private fun format4x4Scan(scannedFaces: Map<String, List<String>>): String {
    val sb = StringBuilder()
    sb.appendLine("96 kare başarıyla tarandı:")
    for (face in FACES_ORDER) {
        val colors = scannedFaces[face.key] ?: emptyList()
        sb.appendLine("${face.key}: ${colors.chunked(4).joinToString(" | ") { it.joinToString("") }}")
    }
    sb.appendLine("\nİpucu: 4×4 çözerken önce merkezleri (2×2 blok), sonra kenar çiftlerini birleştirip 3×3 modunda tamamlayabilirsiniz.")
    return sb.toString().trim()
}
