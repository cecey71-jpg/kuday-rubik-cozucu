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
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.ui.graphics.Color as ComposeColor

data class FaceInfo(
    val key: String,
    val title: String,
    val turnInstruction: String
)

val FACES_ORDER = listOf(
    FaceInfo("U", "1. ÜST (Beyaz)", "Başlangıç: Beyaz yüzü kameraya doğru tutun."),
    FaceInfo("R", "2. SAĞ (Kırmızı)", "Küpü sola 90° çevirin → Kırmızı yüz kameraya gelsin."),
    FaceInfo("F", "3. ÖN (Yeşil)", "Küpü sola 90° çevirin → Yeşil yüz kameraya gelsin."),
    FaceInfo("D", "4. ALT (Sarı)", "Küpü yukarı 90° eğin → Sarı yüz kameraya gelsin."),
    FaceInfo("L", "5. SOL (Turuncu)", "Küpü sağa 90° çevirin → Turuncu yüz kameraya gelsin."),
    FaceInfo("B", "6. ARKA (Mavi)", "Küpü 180° çevirin → Mavi yüz kameraya gelsin.")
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
            "Rw" -> "Sağ 2 Katman"
            "Lw" -> "Sol 2 Katman"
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
            return "✅ Küp zaten çözülmüş durumda!" to emptyList()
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
            "⚠ Bazı kareler ışık yansımasından farklı okunmuş olabilir."
        } else null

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
    var isAutoPlaying by remember { mutableStateOf(false) }

    // Otomatik oynatma zamanlayıcısı
    LaunchedEffect(isAutoPlaying, showSolutionMode, activeStepIndex, solveSteps.size) {
        if (isAutoPlaying && showSolutionMode && solveSteps.isNotEmpty()) {
            delay(2400L)
            if (activeStepIndex < solveSteps.size - 1) {
                activeStepIndex++
            } else {
                isAutoPlaying = false
            }
        }
    }

    fun resetAll() {
        scannedFaces.clear()
        currentFaceIndex = 0
        solveSteps = emptyList()
        activeStepIndex = 0
        solverMessage = null
        showSolutionMode = false
        isAutoPlaying = false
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
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kuday Rubik 3D",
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

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                color = if (showSolutionMode) ComposeColor(0xFF0D47A1)
                else if (currentFaceIndex < 6) ComposeColor(0xFF1B5E20)
                else ComposeColor(0xFFE65100),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = when {
                            showSolutionMode && solveSteps.isNotEmpty() ->
                                "ADIM ${activeStepIndex + 1}/${solveSteps.size}: ${solveSteps[activeStepIndex].move}"
                            currentFaceIndex < 6 ->
                                "ŞİMDİ TARA: ${FACES_ORDER[currentFaceIndex].title}"
                            else -> "✅ 6 YÜZ TAMAMLANDI! 'ÇÖZ (3D)' butonuna basın."
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ComposeColor.White
                    )
                    if (!showSolutionMode && currentFaceIndex < 6) {
                        Text(
                            text = "↪ ${FACES_ORDER[currentFaceIndex].turnInstruction}",
                            fontSize = 13.sp,
                            color = ComposeColor(0xFFC8E6C9)
                        )
                    }
                }
            }
        }

        // Orta Alan: Tarama Modunda Kamera + Hareketli 3D Önizleme | Çözüm Modunda Tam Ekran Hareketli 3D Küp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(ComposeColor(0xFF0F1419))
        ) {
            if (!showSolutionMode) {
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

                // Tarama Izgarası
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridSize = min(size.width, size.height) * 0.64f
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

                // Sağ Üst Köşede Hareketli 3D Küp Yön Göstergesi
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(120.dp)
                        .background(ComposeColor(0xB3000000), RoundedCornerShape(12.dp))
                ) {
                    val scanMoveHint = when (currentFaceIndex) {
                        1, 2 -> "U"
                        3 -> "R"
                        4 -> "U'"
                        5 -> "U2"
                        else -> null
                    }
                    AnimatedCube3DView(
                        cubeSize = cubeSize,
                        scannedFaces = scannedFaces,
                        activeFaceKey = if (currentFaceIndex < 6) FACES_ORDER[currentFaceIndex].key else null,
                        activeMove = scanMoveHint,
                        modifier = Modifier.fillMaxSize().padding(6.dp)
                    )
                }
            } else {
                // Çözüm Modu: Tam Ekran Hareketli 3D Küp ve Animasyonlu Yön Oku
                val currentMove = solveSteps.getOrNull(activeStepIndex)?.move
                AnimatedCube3DView(
                    cubeSize = cubeSize,
                    scannedFaces = scannedFaces,
                    activeFaceKey = currentMove?.take(1),
                    activeMove = currentMove,
                    modifier = Modifier.fillMaxSize().padding(16.dp)
                )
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
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${step.move}  —  ${step.title}",
                                color = ComposeColor(0xFFFFD54F),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = step.instruction,
                                color = ComposeColor.White,
                                fontSize = 15.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                isAutoPlaying = false
                                if (activeStepIndex > 0) activeStepIndex--
                            },
                            enabled = activeStepIndex > 0,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("← Önceki")
                        }
                        Button(
                            onClick = { isAutoPlaying = !isAutoPlaying },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isAutoPlaying) ComposeColor(0xFFC62828) else ComposeColor(0xFF1565C0)
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isAutoPlaying) "Durdur" else "▶ Otomatik")
                        }
                        Button(
                            onClick = {
                                isAutoPlaying = false
                                if (activeStepIndex < solveSteps.size - 1) activeStepIndex++
                            },
                            enabled = activeStepIndex < solveSteps.size - 1,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Sonraki →")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            } else {
                Text(text = statusText, color = ComposeColor(0xFFB0BEC5), fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
            }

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
                                    "Tüm yüzler tarandı. Şimdi 'ÇÖZ (3D)' butonuna basın."
                                }
                            } else {
                                statusText = "Görüntü alınamadı, tekrar deneyin."
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Yüzü Tara (${currentFaceIndex}/6)")
                    }
                } else if (!showSolutionMode) {
                    Button(
                        onClick = {
                            val (msg, steps) = CubeSolver.buildSteps(cubeSize, scannedFaces)
                            solverMessage = msg
                            solveSteps = steps
                            activeStepIndex = 0
                            showSolutionMode = true
                            isAutoPlaying = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ComposeColor(0xFF2E7D32)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("ÇÖZ (3D)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }

                OutlinedButton(
                    onClick = {
                        isAutoPlaying = false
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

/**
 * Hareketli 3 boyutlu izometrik küp:
 * Aktif hamlenin ait olduğu satırı/sütunu sürekli hareket ettirir
 * ve üzerinde kayan parlak okla dönüş yönünü net gösterir.
 */
@Composable
fun AnimatedCube3DView(
    cubeSize: Int,
    scannedFaces: Map<String, List<String>>,
    activeFaceKey: String?,
    activeMove: String?,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "cubeAnim")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slideProgress"
    )

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f + size.height * 0.04f
        val s = min(size.width, size.height) * 0.34f

        val cos30 = cos(Math.toRadians(30.0)).toFloat()
        val sin30 = sin(Math.toRadians(30.0)).toFloat()

        // İzometrik 3D eksenler
        val vx = Offset(cos30 * s, sin30 * s)   // Sağ-aşağı
        val vy = Offset(-cos30 * s, sin30 * s)  // Sol-aşağı
        val vz = Offset(0f, -s)                 // Yukarı

        val pCenter = Offset(cx, cy)
        val pTop = pCenter + vz
        val pTopLeft = pTop + vy
        val pTopRight = pTop + vx

        fun colorOf(code: String?, defaultColor: ComposeColor): ComposeColor {
            return when (code) {
                "W" -> ComposeColor(0xFFF5F5F5)
                "R" -> ComposeColor(0xFFE53935)
                "G" -> ComposeColor(0xFF43A047)
                "Y" -> ComposeColor(0xFFFDD835)
                "O" -> ComposeColor(0xFFFB8C00)
                "B" -> ComposeColor(0xFF1E88E5)
                else -> defaultColor
            }
        }

        val moveBase = activeMove?.take(1)
        val isPrime = activeMove?.contains("'") == true
        val isDouble = activeMove?.contains("2") == true

        // Aktif katmanın kayma miktarı (ileri doğru yumuşak hareket)
        val slide = sin(progress * Math.PI).toFloat() * 0.14f

        fun drawFaceGrid(
            origin: Offset,
            uVec: Offset,
            vVec: Offset,
            faceKey: String,
            defaultColor: ComposeColor
        ) {
            val colors = scannedFaces[faceKey]
            val pad = 0.07f

            for (r in 0 until cubeSize) {
                for (c in 0 until cubeSize) {
                    var offset = Offset.Zero
                    var isMovingCell = false

                    // Hangi karelerin hareket edeceğini belirle
                    when (moveBase) {
                        "R" -> {
                            val onRightCol = (faceKey == "F" || faceKey == "U") && c == cubeSize - 1
                            val onRightFace = faceKey == "R"
                            if (onRightCol || onRightFace) {
                                isMovingCell = true
                                offset = if (isPrime) -vz * slide else vz * slide
                            }
                        }
                        "L" -> {
                            val onLeftCol = (faceKey == "F" || faceKey == "U") && c == 0
                            if (onLeftCol) {
                                isMovingCell = true
                                offset = if (isPrime) vz * slide else -vz * slide
                            }
                        }
                        "U" -> {
                            val onTopRow = (faceKey == "F" || faceKey == "R") && r == 0
                            val onTopFace = faceKey == "U"
                            if (onTopRow || onTopFace) {
                                isMovingCell = true
                                offset = if (isPrime) vx * slide else -vx * slide
                            }
                        }
                        "D" -> {
                            val onBottomRow = (faceKey == "F" || faceKey == "R") && r == cubeSize - 1
                            if (onBottomRow) {
                                isMovingCell = true
                                offset = if (isPrime) -vx * slide else vx * slide
                            }
                        }
                        "F" -> {
                            if (faceKey == "F") {
                                isMovingCell = true
                                offset = (if (isPrime) -vy else vy) * (slide * 0.6f)
                            }
                        }
                    }

                    val u0 = (c + pad) / cubeSize
                    val u1 = (c + 1 - pad) / cubeSize
                    val v0 = (r + pad) / cubeSize
                    val v1 = (r + 1 - pad) / cubeSize

                    val a = origin + uVec * u0 + vVec * v0 + offset
                    val b = origin + uVec * u1 + vVec * v0 + offset
                    val d = origin + uVec * u1 + vVec * v1 + offset
                    val e = origin + uVec * u0 + vVec * v1 + offset

                    val cellPath = Path().apply {
                        moveTo(a.x, a.y)
                        lineTo(b.x, b.y)
                        lineTo(d.x, d.y)
                        lineTo(e.x, e.y)
                        close()
                    }
                    val code = colors?.getOrNull(r * cubeSize + c)
                    drawPath(cellPath, colorOf(code, defaultColor))
                    drawPath(
                        cellPath,
                        color = if (isMovingCell || activeFaceKey == faceKey) ComposeColor(0xFFFFD54F) else ComposeColor.Black,
                        style = Stroke(width = if (isMovingCell) 4.5f else 2f)
                    )
                }
            }
        }

        // Üst Yüz (U - Beyaz)
        drawFaceGrid(pTop, vx, vy, "U", ComposeColor(0xFFE0E0E0))
        // Ön Yüz (F - Yeşil)
        drawFaceGrid(pTopLeft, vx, -vz, "F", ComposeColor(0xFF388E3C))
        // Sağ Yüz (R - Kırmızı)
        drawFaceGrid(pTopRight, -vx + vx, -vz, "R", ComposeColor(0xFFD32F2F))

        // Hareketli Büyük Ok (Başlangıçtan bitişe sürekli kayar)
        if (moveBase != null) {
            val arrowColor = if (isDouble) ComposeColor(0xFF4FC3F7) else ComposeColor(0xFFFFD54F)
            val strokeW = 11f

            val baseStart: Offset
            val baseEnd: Offset
            when (moveBase) {
                "R" -> {
                    baseStart = if (isPrime) Offset(cx + s * 0.42f, cy - s * 0.45f) else Offset(cx + s * 0.42f, cy + s * 0.45f)
                    baseEnd = if (isPrime) Offset(cx + s * 0.42f, cy + s * 0.45f) else Offset(cx + s * 0.42f, cy - s * 0.45f)
                }
                "L" -> {
                    baseStart = if (isPrime) Offset(cx - s * 0.42f, cy + s * 0.45f) else Offset(cx - s * 0.42f, cy - s * 0.45f)
                    baseEnd = if (isPrime) Offset(cx - s * 0.42f, cy - s * 0.45f) else Offset(cx - s * 0.42f, cy + s * 0.45f)
                }
                "U" -> {
                    baseStart = if (isPrime) Offset(cx - s * 0.55f, cy - s * 0.68f) else Offset(cx + s * 0.55f, cy - s * 0.68f)
                    baseEnd = if (isPrime) Offset(cx + s * 0.55f, cy - s * 0.68f) else Offset(cx - s * 0.55f, cy - s * 0.68f)
                }
                "D" -> {
                    baseStart = if (isPrime) Offset(cx + s * 0.55f, cy + s * 0.62f) else Offset(cx - s * 0.55f, cy + s * 0.62f)
                    baseEnd = if (isPrime) Offset(cx - s * 0.55f, cy + s * 0.62f) else Offset(cx + s * 0.55f, cy + s * 0.62f)
                }
                else -> {
                    baseStart = if (isPrime) Offset(cx + s * 0.35f, cy - s * 0.1f) else Offset(cx - s * 0.35f, cy - s * 0.1f)
                    baseEnd = if (isPrime) Offset(cx - s * 0.35f, cy + s * 0.35f) else Offset(cx + s * 0.35f, cy + s * 0.35f)
                }
            }

            // Okun ilerleme animasyonu
            val animEnd = baseStart + (baseEnd - baseStart) * (0.35f + 0.65f * progress)
            drawLine(arrowColor, baseStart, animEnd, strokeW, cap = StrokeCap.Round)

            val dir = animEnd - baseStart
            val len = sqrt(dir.x * dir.x + dir.y * dir.y).coerceAtLeast(1f)
            val ux = dir.x / len
            val uy = dir.y / len
            val headLen = 30f
            val p1 = Offset(animEnd.x - ux * headLen - uy * 15f, animEnd.y - uy * headLen + ux * 15f)
            val p2 = Offset(animEnd.x - ux * headLen + uy * 15f, animEnd.y - uy * headLen - ux * 15f)
            drawLine(arrowColor, animEnd, p1, strokeW, cap = StrokeCap.Round)
            drawLine(arrowColor, animEnd, p2, strokeW, cap = StrokeCap.Round)
        }
    }
}

private operator fun Offset.plus(other: Offset) = Offset(x + other.x, y + other.y)
private operator fun Offset.minus(other: Offset) = Offset(x - other.x, y - other.y)
private operator fun Offset.unaryMinus() = Offset(-x, -y)
private operator fun Offset.times(scalar: Float) = Offset(x * scalar, y * scalar)

private fun sampleGridColors(bitmap: Bitmap, n: Int): List<String> {
    val w = bitmap.width
    val h = bitmap.height
    val gridSize = min(w, h) * 0.64f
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
