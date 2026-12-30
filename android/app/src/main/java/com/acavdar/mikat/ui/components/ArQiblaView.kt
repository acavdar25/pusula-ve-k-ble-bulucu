package com.acavdar.mikat.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.acavdar.mikat.core.QiblaMath
import kotlin.math.abs

/**
 * Kamerayla Canlı Kıble (AR Kıble Modu).
 * Harici ağır kütüphane olmadan doğrudan Android Camera2 + TextureView kullanır
 * ve gerçek dünya görüntüsü üzerine canlı Kâbe hedefi ile yön rehberi bindirir.
 */
@Composable
fun ArQiblaView(
    heading: Double,
    qiblaBearing: Double,
    distanceKm: Double,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val guidance = remember(heading, qiblaBearing) {
        QiblaMath.getQiblaGuidance(heading, qiblaBearing, tolerance = 5.0)
    }
    val signedDiff = remember(heading, qiblaBearing) {
        QiblaMath.signedAngleDiff(heading, qiblaBearing)
    }
    // Yatay görüş alanı (~60°) içinde Kâbe işaretinin X ofseti (-1f .. +1f)
    val horizontalFrac = (signedDiff / 32.0).toFloat().coerceIn(-1.15f, 1.15f)
    val inView = abs(signedDiff) <= 34.0

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(360.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0A1614))
    ) {
        if (!hasCameraPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = Color(0xFFE7C67A),
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Kamerayla Canlı Kıble (AR)",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Telefonunuzu kaldırıp gerçek görüntü üzerinde Kâbe yönünü görebilmek için kamera iznine ihtiyaç vardır.",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F6B50))
                ) {
                    Text("Kamerayı Aç", color = Color.White)
                }
            }
        } else {
            Camera2PreviewSurface(modifier = Modifier.fillMaxSize())

            // Hafif okunabilirlik gölgesi (üst & alt)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(105.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
            )

            // Üst telemetri barı
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                    Text(
                        text = "AR KIBLE • ${qiblaBearing.toInt()}°",
                        color = Color(0xFFF5DC9B),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                    Text(
                        text = "${distanceKm.toInt()} km",
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Orta nişangâh ve hareketli Kâbe İşaretçisi
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val offsetX = (maxWidth * 0.42f) * horizontalFrac
                if (inView) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (guidance.aligned) Color(0xDD0F6B50) else Color(0xCC161B1A),
                        border = BorderStroke(
                            2.dp,
                            if (guidance.aligned) Color(0xFFFFE08A) else Color(0xFFE7C67A)
                        ),
                        modifier = Modifier.offset(x = offsetX)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("🕋", fontSize = 26.sp)
                            Text(
                                text = if (guidance.aligned) "KIBLE HİZALANDI" else "KÂBE",
                                color = Color(0xFFFFF2C2),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    // Kâbe görüş alanı dışındaysa kenarda ok rehberi
                    val turnRight = signedDiff > 0
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xCC141B1A),
                        border = BorderStroke(1.5.dp, Color(0xFFE7C67A)),
                        modifier = Modifier
                            .align(if (turnRight) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = if (turnRight) "Kâbe Sağa ${abs(signedDiff).toInt()}° →" else "← Sola ${abs(signedDiff).toInt()}° Kâbe",
                            color = Color(0xFFF5DC9B),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Alt yön durumu şeridi
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (guidance.aligned) Color(0xE60F6B50) else Color(0xCC111817),
                border = BorderStroke(1.dp, if (guidance.aligned) Color(0xFFFFE08A) else Color.White.copy(alpha = 0.2f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Explore,
                        contentDescription = null,
                        tint = Color(0xFFF5DC9B),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = guidance.label,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    )
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun Camera2PreviewSurface(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var cameraDevice by remember { mutableStateOf<CameraDevice?>(null) }
    var captureSession by remember { mutableStateOf<CameraCaptureSession?>(null) }

    val bgThread = remember {
        HandlerThread("IkraArCamera").apply { start() }
    }
    val bgHandler = remember(bgThread) { Handler(bgThread.looper) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { captureSession?.close() }
            runCatching { cameraDevice?.close() }
            runCatching { bgThread.quitSafely() }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                        openBackCamera(ctx, st, bgHandler, onOpened = { cam, sess ->
                            cameraDevice = cam
                            captureSession = sess
                        })
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        runCatching { captureSession?.close() }
                        runCatching { cameraDevice?.close() }
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
            }
        }
    )
}

@SuppressLint("MissingPermission")
private fun openBackCamera(
    context: Context,
    surfaceTexture: SurfaceTexture,
    handler: Handler,
    onOpened: (CameraDevice, CameraCaptureSession) -> Unit
) {
    runCatching {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val backId = manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: manager.cameraIdList.firstOrNull() ?: return

        manager.openCamera(backId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                runCatching {
                    surfaceTexture.setDefaultBufferSize(1280, 720)
                    val surface = Surface(surfaceTexture)
                    val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(surface)
                        set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                    }
                    @Suppress("DEPRECATION")
                    camera.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            runCatching {
                                session.setRepeatingRequest(builder.build(), null, handler)
                                onOpened(camera, session)
                            }
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {}
                    }, handler)
                }
            }

            override fun onDisconnected(camera: CameraDevice) {
                runCatching { camera.close() }
            }

            override fun onError(camera: CameraDevice, error: Int) {
                runCatching { camera.close() }
            }
        }, handler)
    }
}
