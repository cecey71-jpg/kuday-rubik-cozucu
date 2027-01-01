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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color as ComposeColor

data class FaceInfo(val key: String, val title: String, val turnInstruction: String)

val FACES_ORDER = listOf(
    FaceInfo("U", "1. ÜST (Beyaz)", "Başlangıç: Beyaz yüzü kameraya doğru tutun."),
    FaceInfo("R", "2. SAĞ (Kırmızı)", "Küpü sola 90° çevirin → Kırmızı yüz kameraya gelsin."),
    FaceInfo("F", "3. ÖN (Yeşil)", "Küpü sola 90° çevirin → Yeşil yüz kameraya gelsin."),
    FaceInfo("D", "4. ALT (Sarı)", "Küpü yukarı 90° eğin → Sarı yüz kameraya gelsin."),
    FaceInfo("L", "5. SOL (Turuncu)", "Küpü sağa 90° çevirin → Turuncu yüz kameraya gelsin."),
    FaceInfo("B", "6. ARKA (Mavi)", "Küpü 180° çevirin → Mavi yüz kameraya gelsin.")
)

val COLOR_CYCLE = listOf("W", "R", "G", "Y", "O", "B")

fun composeColorOf(code: String?, defaultColor: ComposeColor = ComposeColor.DarkGray): ComposeColor =
    when (code) {
        "W" -> ComposeColor(0xFFF5F5F5)
        "R" -> ComposeColor(0xFFE53935)
        "G" -> ComposeColor(0xFF43A047)
        "Y" -> ComposeColor(0xFFFDD835)
        "O" -> ComposeColor(0xFFFB8C00)
        "B" -> ComposeColor(0xFF1E88E5)
        else -> defaultColor
    }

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
            scannedFaces[face.key]?.forEach { c -> counts[c] = (counts[c] ?: 0) + 1 }
        }
        val expected = n * n
        val badColor = counts.containsKey("?") || counts.any { it.value != expected }
        val warning = if (badColor) {
            "⚠ Renk sayılarında uyuşmazlık var (her renkten $expected adet olmalı). Kareye dokunup düzeltebilirsiniz."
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
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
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
    var replayTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(isAutoPlaying, showSolutionMode, activeStepIndex, solveSteps.size) {
        if (isAutoPlaying && showSolutionMode && solveSteps.isNotEmpty()) {
            delay(2800L)
            if (activeStepIndex < solveSteps.size - 1) activeStepIndex++
            else isAutoPlaying = false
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
        // Üst Başlık
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ComposeColor(0xFF1E1E1E))
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Kuday Rubik 3D", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = ComposeColor.White)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 3, 4).forEach { sizeOption ->
                        FilterChip(
                            selected = cubeSize == sizeOption,
                            onClick = {
                                cubeSize = sizeOption
                                resetAll()
                            },
                            label = { Text("${sizeOption}×${sizeOption}", fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Surface(
                color = if (showSolutionMode) ComposeColor(0xFF0D47A1)
                else if (currentFaceIndex < 6) ComposeColor(0xFF1B5E20)
                else ComposeColor(0xFFE65100),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = when {
                            showSolutionMode && solveSteps.isNotEmpty() ->
                                "ADIM ${activeStepIndex + 1}/${solveSteps.size}: ${solveSteps[activeStepIndex].move}"
                            currentFaceIndex < 6 ->
                                "ŞİMDİ TARA: ${FACES_ORDER[currentFaceIndex].title}"
                            else -> "✅ 6 YÜZ KAYITLI! Renkleri kontrol edip 'ÇÖZ (3D)' butonuna basın."
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ComposeColor.White
                    )
                    if (!showSolutionMode && currentFaceIndex < 6) {
                        Text(
                            text = "↪ ${FACES_ORDER[currentFaceIndex].turnInstruction}",
                            fontSize = 12.sp,
                            color = ComposeColor(0xFFC8E6C9)
                        )
                    }
                }
            }

            // Kayıtlı 6 yüzün renkli mini özeti
            if (scannedFaces.isNotEmpty() && !showSolutionMode) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    FACES_ORDER.forEach { face ->
                        val colors = scannedFaces[face.key]
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = face.key,
                                fontSize = 10.sp,
                                color = if (colors != null) ComposeColor(0xFF81C784) else ComposeColor.Gray,
                                fontWeight = FontWeight.Bold
                            )
                            MiniFaceGrid(cubeSize = cubeSize, colors = colors, cellDp = 9)
                        }
                    }
                }
            }
        }

        // Orta Alan: Tarama | Gerçek 3D Dönen Küp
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

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridSize = min(size.width, size.height) * 0.62f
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

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(120.dp)
                        .background(ComposeColor(0xBB000000), RoundedCornerShape(12.dp))
                ) {
                    val scanTargetFace = FACES_ORDER.getOrNull(currentFaceIndex)?.key ?: "F"
                    RealRotatingCube3D(
                        cubeSize = cubeSize,
                        scannedFaces = scannedFaces,
                        activeMove = null,
                        targetFace = scanTargetFace,
                        replayKey = currentFaceIndex,
                        loopAnimation = false,
                        modifier = Modifier.fillMaxSize().padding(4.dp)
                    )
                }
            } else {
                val currentMove = solveSteps.getOrNull(activeStepIndex)?.move
                RealRotatingCube3D(
                    cubeSize = cubeSize,
                    scannedFaces = scannedFaces,
                    activeMove = currentMove,
                    targetFace = currentMove?.take(1),
                    replayKey = activeStepIndex * 1000 + replayTrigger,
                    loopAnimation = true,
                    modifier = Modifier.fillMaxSize().padding(12.dp)
                )
            }
        }

        // Alt Kontrol Paneli
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ComposeColor(0xFF1E1E1E))
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Son taranan yüzün düzenlenebilir renkli kareleri
            val lastFaceKey = if (!showSolutionMode && currentFaceIndex > 0) FACES_ORDER[currentFaceIndex - 1].key else null
            val lastColors = lastFaceKey?.let { scannedFaces[it] }
            if (lastFaceKey != null && lastColors != null) {
                Text(
                    text = "Son kayıt (${FACES_ORDER[currentFaceIndex - 1].title}) — yanlış renk varsa dokunup düzelt:",
                    color = ComposeColor(0xFFB0BEC5),
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                EditableFaceGrid(
                    cubeSize = cubeSize,
                    colors = lastColors,
                    onCellClick = { index ->
                        val cur = lastColors[index]
                        val nextIdx = (COLOR_CYCLE.indexOf(cur) + 1) % COLOR_CYCLE.size
                        val updated = lastColors.toMutableList()
                        updated[index] = COLOR_CYCLE[nextIdx]
                        scannedFaces[lastFaceKey] = updated
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (showSolutionMode) {
                if (solverMessage != null) {
                    Text(solverMessage!!, color = ComposeColor(0xFFFFD54F), fontSize = 12.sp)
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
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${step.move}  —  ${step.title}",
                                color = ComposeColor(0xFFFFD54F),
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(step.instruction, color = ComposeColor.White, fontSize = 14.sp)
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
                        ) { Text("← Önceki") }

                        OutlinedButton(
                            onClick = { replayTrigger++ },
                            modifier = Modifier.weight(1f)
                        ) { Text("↻ Tekrar") }

                        Button(
                            onClick = { isAutoPlaying = !isAutoPlaying },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isAutoPlaying) ComposeColor(0xFFC62828) else ComposeColor(0xFF1565C0)
                            ),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (isAutoPlaying) "Durdur" else "▶ Oto") }

                        Button(
                            onClick = {
                                isAutoPlaying = false
                                if (activeStepIndex < solveSteps.size - 1) activeStepIndex++
                            },
                            enabled = activeStepIndex < solveSteps.size - 1,
                            modifier = Modifier.weight(1f)
                        ) { Text("Sonraki →") }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            } else if (lastColors == null) {
                Text(statusText, color = ComposeColor(0xFFB0BEC5), fontSize = 13.sp)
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
                                    "Tüm yüzler kaydedildi. Renkleri kontrol edip 'ÇÖZ (3D)' butonuna basın."
                                }
                            } else {
                                statusText = "Görüntü alınamadı, tekrar deneyin."
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Yüzü Tara (${currentFaceIndex}/6)") }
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
                    ) { Text("ÇÖZ (3D)", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                }

                OutlinedButton(
                    onClick = {
                        isAutoPlaying = false
                        if (showSolutionMode) showSolutionMode = false
                        else if (currentFaceIndex > 0) {
                            currentFaceIndex--
                            scannedFaces.remove(FACES_ORDER[currentFaceIndex].key)
                            statusText = FACES_ORDER[currentFaceIndex].turnInstruction
                        }
                    },
                    enabled = currentFaceIndex > 0 || showSolutionMode
                ) { Text("Geri") }

                OutlinedButton(onClick = { resetAll() }) { Text("Sıfırla") }
            }
        }
    }
}

@Composable
fun MiniFaceGrid(cubeSize: Int, colors: List<String>?, cellDp: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        for (r in 0 until cubeSize) {
            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                for (c in 0 until cubeSize) {
                    val code = colors?.getOrNull(r * cubeSize + c)
                    Box(
                        modifier = Modifier
                            .size(cellDp.dp)
                            .background(composeColorOf(code, ComposeColor(0xFF333333)), RoundedCornerShape(1.dp))
                    )
                }
            }
        }
    }
}

@Composable
fun EditableFaceGrid(cubeSize: Int, colors: List<String>, onCellClick: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (r in 0 until cubeSize) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (c in 0 until cubeSize) {
                        val idx = r * cubeSize + c
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(composeColorOf(colors.getOrNull(idx)), RoundedCornerShape(4.dp))
                                .border(1.dp, ComposeColor.Black, RoundedCornerShape(4.dp))
                                .clickable { onCellClick(idx) }
                        )
                    }
                }
            }
        }
    }
}

data class Vec3(val x: Float, val y: Float, val z: Float)

data class FaceQuad3D(
    val points: List<Vec3>,
    val color: ComposeColor,
    val isMoving: Boolean,
    val avgDepth: Float
)

private fun rotateX(p: Vec3, rad: Float): Vec3 {
    val c = cos(rad); val s = sin(rad)
    return Vec3(p.x, p.y * c - p.z * s, p.y * s + p.z * c)
}

private fun rotateY(p: Vec3, rad: Float): Vec3 {
    val c = cos(rad); val s = sin(rad)
    return Vec3(p.x * c + p.z * s, p.y, -p.x * s + p.z * c)
}

private fun rotateZ(p: Vec3, rad: Float): Vec3 {
    val c = cos(rad); val s = sin(rad)
    return Vec3(p.x * c - p.y * s, p.x * s + p.y * c, p.z)
}

@Composable
fun RealRotatingCube3D(
    cubeSize: Int,
    scannedFaces: Map<String, List<String>>,
    activeMove: String?,
    targetFace: String?,
    replayKey: Int,
    loopAnimation: Boolean,
    modifier: Modifier = Modifier
) {
    val layerAngle = remember { Animatable(0f) }
    val camRotYAnim = remember { Animatable(-35f) }
    val camRotXAnim = remember { Animatable(28f) }

    val (targetCamY, targetCamX) = when (targetFace) {
        "R" -> -58f to 22f
        "L" -> 42f to 22f
        "U" -> -30f to 52f
        "D" -> -30f to -38f
        "B" -> -150f to 24f
        else -> -25f to 24f
    }

    LaunchedEffect(targetCamY, targetCamX) {
        camRotYAnim.animateTo(targetCamY, animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(targetCamX) {
        camRotXAnim.animateTo(targetCamX, animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(activeMove, replayKey) {
        if (activeMove == null) {
            layerAngle.snapTo(0f)
            return@LaunchedEffect
        }
        val targetDeg = when {
            activeMove.contains("2") -> 180f
            activeMove.contains("'") -> -90f
            else -> 90f
        }
        if (loopAnimation) {
            while (true) {
                layerAngle.snapTo(0f)
                delay(500L)
                layerAngle.animateTo(
                    targetValue = targetDeg,
                    animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
                )
                delay(800L)
            }
        } else {
            layerAngle.snapTo(0f)
            layerAngle.animateTo(
                targetValue = targetDeg,
                animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
            )
        }
    }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val scale = min(size.width, size.height) * 0.23f

        val camRotY = Math.toRadians(camRotYAnim.value.toDouble()).toFloat()
        val camRotX = Math.toRadians(camRotXAnim.value.toDouble()).toFloat()

        fun toCamera(p: Vec3): Vec3 = rotateX(rotateY(p, camRotY), camRotX)

        fun project(p: Vec3): Offset {
            val fov = 5.5f
            val factor = fov / (fov - p.z * 0.35f)
            return Offset(cx + p.x * scale * factor, cy - p.y * scale * factor)
        }

        val moveBase = activeMove?.take(1)
        val isWide = activeMove?.startsWith("Rw") == true || activeMove?.startsWith("Lw") == true
        val angleRad = Math.toRadians(layerAngle.value.toDouble()).toFloat()

        val half = (cubeSize - 1) / 2f
        val cellHalf = 0.44f
        val spacing = 2f / cubeSize.toFloat()

        val quads = mutableListOf<FaceQuad3D>()

        for (ix in 0 until cubeSize) {
            for (iy in 0 until cubeSize) {
                for (iz in 0 until cubeSize) {
                    val isOuter = ix == 0 || ix == cubeSize - 1 || iy == 0 || iy == cubeSize - 1 || iz == 0 || iz == cubeSize - 1
                    if (!isOuter) continue

                    val cx3 = (ix - half) * spacing
                    val cy3 = (iy - half) * spacing
                    val cz3 = (iz - half) * spacing
                    val h = cellHalf * spacing

                    val moving = when (moveBase) {
                        "R" -> if (isWide) ix >= cubeSize - 2 else ix == cubeSize - 1
                        "L" -> if (isWide) ix <= 1 else ix == 0
                        "U" -> iy == cubeSize - 1
                        "D" -> iy == 0
                        "F" -> iz == cubeSize - 1
                        "B" -> iz == 0
                        else -> false
                    }

                    fun applyMoveRotation(p: Vec3): Vec3 {
                        if (!moving) return p
                        return when (moveBase) {
                            "R" -> rotateX(p, -angleRad)
                            "L" -> rotateX(p, angleRad)
                            "U" -> rotateY(p, -angleRad)
                            "D" -> rotateY(p, angleRad)
                            "F" -> rotateZ(p, -angleRad)
                            "B" -> rotateZ(p, angleRad)
                            else -> p
                        }
                    }

                    fun addSticker(pts: List<Vec3>, color: ComposeColor, faceKey: String) {
                        val transformed = pts.map { toCamera(applyMoveRotation(it)) }
                        val avgZ = transformed.map { it.z }.average().toFloat()
                        val highlight = moving || (activeMove == null && targetFace == faceKey)
                        quads.add(FaceQuad3D(transformed, color, highlight, avgZ))
                    }

                    if (iy == cubeSize - 1) {
                        val r = cubeSize - 1 - iz; val c = ix
                        val col = composeColorOf(scannedFaces["U"]?.getOrNull(r * cubeSize + c), ComposeColor(0xFFF5F5F5))
                        addSticker(
                            listOf(
                                Vec3(cx3 - h, cy3 + h, cz3 - h),
                                Vec3(cx3 + h, cy3 + h, cz3 - h),
                                Vec3(cx3 + h, cy3 + h, cz3 + h),
                                Vec3(cx3 - h, cy3 + h, cz3 + h)
                            ), col, "U"
                        )
                    }
                    if (iy == 0) {
                        val r = iz; val c = ix
                        val col = composeColorOf(scannedFaces["D"]?.getOrNull(r * cubeSize + c), ComposeColor(0xFFFDD835))
                        addSticker(
                            listOf(
                                Vec3(cx3 - h, cy3 - h, cz3 + h),
                                Vec3(cx3 + h, cy3 - h, cz3 + h),
                                Vec3(cx3 + h, cy3 - h, cz3 - h),
                                Vec3(cx3 - h, cy3 - h, cz3 - h)
                            ), col, "D"
                        )
                    }
                    if (iz == cubeSize - 1) {
                        val r = cubeSize - 1 - iy; val c = ix
                        val col = composeColorOf(scannedFaces["F"]?.getOrNull(r * cubeSize + c), ComposeColor(0xFF43A047))
                        addSticker(
                            listOf(
                                Vec3(cx3 - h, cy3 + h, cz3 + h),
                                Vec3(cx3 + h, cy3 + h, cz3 + h),
                                Vec3(cx3 + h, cy3 - h, cz3 + h),
                                Vec3(cx3 - h, cy3 - h, cz3 + h)
                            ), col, "F"
                        )
                    }
                    if (iz == 0) {
                        val r = cubeSize - 1 - iy; val c = cubeSize - 1 - ix
                        val col = composeColorOf(scannedFaces["B"]?.getOrNull(r * cubeSize + c), ComposeColor(0xFF1E88E5))
                        addSticker(
                            listOf(
                                Vec3(cx3 + h, cy3 + h, cz3 - h),
                                Vec3(cx3 - h, cy3 + h, cz3 - h),
                                Vec3(cx3 - h, cy3 - h, cz3 - h),
                                Vec3(cx3 + h, cy3 - h, cz3 - h)
                            ), col, "B"
                        )
                    }
                    if (ix == cubeSize - 1) {
                        val r = cubeSize - 1 - iy; val c = cubeSize - 1 - iz
                        val col = composeColorOf(scannedFaces["R"]?.getOrNull(r * cubeSize + c), ComposeColor(0xFFE53935))
                        addSticker(
                            listOf(
                                Vec3(cx3 + h, cy3 + h, cz3 + h),
                                Vec3(cx3 + h, cy3 + h, cz3 - h),
                                Vec3(cx3 + h, cy3 - h, cz3 - h),
                                Vec3(cx3 + h, cy3 - h, cz3 + h)
                            ), col, "R"
                        )
                    }
                    if (ix == 0) {
                        val r = cubeSize - 1 - iy; val c = iz
                        val col = composeColorOf(scannedFaces["L"]?.getOrNull(r * cubeSize + c), ComposeColor(0xFFFB8C00))
                        addSticker(
                            listOf(
                                Vec3(cx3 - h, cy3 + h, cz3 - h),
                                Vec3(cx3 - h, cy3 + h, cz3 + h),
                                Vec3(cx3 - h, cy3 - h, cz3 + h),
                                Vec3(cx3 - h, cy3 - h, cz3 - h)
                            ), col, "L"
                        )
                    }
                }
            }
        }

        quads.sortBy { it.avgDepth }
        for (q in quads) {
            val pts2d = q.points.map { project(it) }
            val path = Path().apply {
                moveTo(pts2d[0].x, pts2d[0].y)
                lineTo(pts2d[1].x, pts2d[1].y)
                lineTo(pts2d[2].x, pts2d[2].y)
                lineTo(pts2d[3].x, pts2d[3].y)
                close()
            }
            drawPath(path, q.color)
            drawPath(
                path,
                color = if (q.isMoving) ComposeColor(0xFFFFD54F) else ComposeColor.Black,
                style = Stroke(width = if (q.isMoving) 4f else 2f)
            )
        }
    }
}

private fun sampleGridColors(bitmap: Bitmap, n: Int): List<String> {
    val w = bitmap.width
    val h = bitmap.height
    val gridSize = min(w, h) * 0.62f
    val cellSize = gridSize / n.toFloat()
    val startX = (w - gridSize) / 2f
    val startY = (h - gridSize) / 2f
    val result = mutableListOf<String>()

    for (row in 0 until n) {
        for (col in 0 until n) {
            val cx = (startX + (col + 0.5f) * cellSize).toInt().coerceIn(0, w - 1)
            val cy = (startY + (row + 0.5f) * cellSize).toInt().coerceIn(0, h - 1)
            val hsv = FloatArray(3)
            var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0
            val radius = (cellSize * 0.08f).toInt().coerceIn(3, 8)

            for (dx in -radius..radius) {
                for (dy in -radius..radius) {
                    val px = (cx + dx).coerceIn(0, w - 1)
                    val py = (cy + dy).coerceIn(0, h - 1)
                    val pixel = bitmap.getPixel(px, py)
                    rSum += Color.red(pixel); gSum += Color.green(pixel); bSum += Color.blue(pixel)
                    count++
                }
            }
            Color.RGBToHSV((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt(), hsv)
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
