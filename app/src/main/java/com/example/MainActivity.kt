package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.particles.GravitySensorManager
import com.example.particles.InteractiveHeartCanvas
import com.example.particles.ParticleEngine
import com.example.particles.AirGestureCameraView
import com.example.ui.theme.MyApplicationTheme
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.navigationBars // Protect system nav pill
                ) { innerPadding ->
                    HeartParticleWorkspace(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF03010C))
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun HeartParticleWorkspace(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    // Instantiate game engine
    val engine = remember { ParticleEngine(maxParticles = 1500) }

    // Touch points buffer
    val touchPoints = remember { mutableStateListOf<Offset>() }

    // Air gesture camera parameters
    var airGestureEnabled by remember { mutableStateOf(true) }
    var airPoint by remember { mutableStateOf<Offset?>(null) }
    var activeGestureType by remember { mutableStateOf(0) } // 0: Heart, 1: Peace, 2: Open, 3: Fist, 4: Twirl
    val cameraPermissionState = rememberPermissionState(
        android.Manifest.permission.CAMERA
    )

    // Trigger permission request automatically if user checks air gesture toggle
    LaunchedEffect(airGestureEnabled) {
        if (airGestureEnabled && !cameraPermissionState.status.isGranted) {
            cameraPermissionState.launchPermissionRequest()
        }
    }

    // Adjustable sliders & control states
    var modeSelected by remember { mutableStateOf(0) } // 0: Heart Magnet, 1: Stardust Stream, 2: Gravity Orbit
    var paletteSelected by remember { mutableStateOf(0) } // 0: Aurora, 1: Lava, 2: Cyber, 3: Rainbow
    var dampingFactor by remember { mutableStateOf(0.92f) } // motion decay (damping coefficient)
    var pullForce by remember { mutableStateOf(1.0f) } // gravity factor
    var bpmMultiplier by remember { mutableStateOf(75f) } // Heart Beat bpm
    var particleCount by remember { mutableStateOf(800) } // particle limit
    var heartScale by remember { mutableStateOf(1.0f) } // general scaling
    var glowEnabled by remember { mutableStateOf(true) } // quality/performance mode
    var sensorEnabled by remember { mutableStateOf(false) } // gravity accelerometer winds
    var controlsCollapsed by remember { mutableStateOf(true) } // Collapsed on startup for clean, immersive visual
    var showInfoDialog by remember { mutableStateOf(false) } // quick educational popup

    // Gravity accelerometer tracker
    val sensorManager = remember { GravitySensorManager(context) }
    val tiltX by sensorManager.tiltX.collectAsStateWithLifecycle()
    val tiltY by sensorManager.tiltY.collectAsStateWithLifecycle()

    // Bind sensor listener lifecycle
    DisposableEffect(sensorEnabled) {
        if (sensorEnabled) {
            sensorManager.startListening()
        } else {
            sensorManager.stopListening()
        }
        onDispose {
            sensorManager.stopListening()
        }
    }

    // High performance animation loop synced with screen refresh rate
    val tickState = remember { mutableLongStateOf(0L) }
    var lastFrameTime = remember { System.nanoTime() }

    LaunchedEffect(airGestureEnabled, airPoint, activeGestureType) {
        while (isActive) {
            withFrameMillis { time ->
                val now = System.nanoTime()
                // Safely bound frame times to prevent physics glitch spikes
                val dt = ((now - lastFrameTime) / 1_000_000_000f).coerceIn(0.005f, 0.033f)
                lastFrameTime = now

                // Clean Air Tracking: Bypasses screen sliding touch coordinates completely
                val unifiedPoints = if (airGestureEnabled && airPoint != null) {
                    listOf(airPoint!!)
                } else {
                    emptyList()
                }

                engine.update(
                    dt = dt,
                    touchPoints = unifiedPoints,
                    tiltX = tiltX,
                    tiltY = tiltY,
                    bpm = bpmMultiplier,
                    damping = dampingFactor,
                    pullForce = pullForce,
                    mode = modeSelected,
                    paletteIndex = paletteSelected,
                    particleLimit = particleCount,
                    timeSec = time / 1000f,
                    interactiveWind = sensorEnabled,
                    heartScaleSlider = heartScale,
                    activeGesture = activeGestureType
                )

                tickState.longValue = time
            }
        }
    }

    // Modern neon outline color
    val accentColor by animateColorAsState(
        targetValue = when (paletteSelected) {
            0 -> Color(0xFF00F2FE) // Aurora Teal
            1 -> Color(0xFFFF416C) // Lava Crimson
            2 -> Color(0xFF7F00FF) // Cyber Purple
            else -> Color(0xFFFFD700) // Rainbow Gold
        },
        label = "AccentOutline"
    )

    Box(modifier = modifier) {
        // Main Visual Interactive Canvas Canvas
        InteractiveHeartCanvas(
            engine = engine,
            tickState = tickState.longValue,
            touchPoints = emptyList(),
            onTouchPointsChanged = {},
            particleLimit = particleCount,
            isGlowEnabled = glowEnabled,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    controlsCollapsed = true
                }
        )

        // Status Indicator Overlay (Show hand swipe status)
        StatusIndicator(
            activeParticles = particleCount,
            isSensorEnabled = sensorEnabled,
            activePoints = if (airGestureEnabled && airPoint != null) 1 else 0,
            accentColor = accentColor,
            onInfoClick = { showInfoDialog = true },
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .align(Alignment.TopCenter)
        )

        // Floating Setting Panel Toggles
        FloatingSettingsToggle(
            isCollapsed = controlsCollapsed,
            accentColor = accentColor,
            onClick = { controlsCollapsed = !controlsCollapsed },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = if (controlsCollapsed) 32.dp else 415.dp, end = 20.dp)
                // Offset above bottom card sheet when expanded
                .statusBarsPadding()
        )

        // Invisible Air Gesture Camera processing in the background
        if (airGestureEnabled && cameraPermissionState.status.isGranted) {
            AirGestureCameraView(
                onAirGestureDetected = { gx, gy ->
                    if (engine.width > 0 && engine.height > 0) {
                        airPoint = Offset(gx * engine.width, gy * engine.height)
                    }
                },
                onGestureTypeDetected = { gestureType ->
                    activeGestureType = gestureType
                }
            )
        } else {
            airPoint = null
        }

        // Beautiful glassmorphic holographic hand gesture detector HUD overlay
        AnimatedVisibility(
            visible = airGestureEnabled && cameraPermissionState.status.isGranted,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -50 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -50 }),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 74.dp)
                .statusBarsPadding()
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xDD0C011F)),
                border = BorderStroke(1.2.dp, Brush.horizontalGradient(listOf(accentColor.copy(alpha = 0.8f), Color(0xFF8600FF)))),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Text(
                        text = when (activeGestureType) {
                            1 -> "✌️ 比耶 🌟 星星连线和平印记"
                            2 -> "✋ 张开 🌟 恒星膨胀极速扩张"
                            3 -> "✊ 握紧 🌟 黑洞引力坍缩奇点"
                            4 -> "🌀 转圈 🌟 宇宙星云狂飙漩涡"
                            else -> "💖 比心 🌟 恒星凝聚深粉星芯"
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }

        // Bottom Dashboard Panel (Expanded visual card with tabs and sliding modifiers)
        @OptIn(ExperimentalPermissionsApi::class)
        AnimatedVisibility(
            visible = !controlsCollapsed,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding() // Safely wrap system navigation bar
        ) {
            ControlCenterCard(
                modeSelected = modeSelected,
                onModeChange = { modeSelected = it },
                paletteSelected = paletteSelected,
                onPaletteChange = { paletteSelected = it },
                dampingFactor = dampingFactor,
                onDampingChange = { dampingFactor = it },
                pullForce = pullForce,
                onPullChange = { pullForce = it },
                bpmMultiplier = bpmMultiplier,
                onBpmChange = { bpmMultiplier = it },
                particleCount = particleCount,
                onCountChange = { particleCount = it },
                heartScale = heartScale,
                onScaleChange = { heartScale = it },
                glowEnabled = glowEnabled,
                onGlowChange = { glowEnabled = it },
                sensorEnabled = sensorEnabled,
                onSensorChange = { sensorEnabled = it },
                airGestureEnabled = airGestureEnabled,
                onAirGestureChange = { airGestureEnabled = it },
                activeGestureType = activeGestureType,
                onGestureTypeChange = { activeGestureType = it },
                accentColor = accentColor,
                onTriggerExplode = { engine.triggerExplosion(force = 550f) },
                onResetEngine = {
                    engine.initLayout(engine.width, engine.height)
                    engine.triggerExplosion(force = 220f)
                },
                onCollapse = { controlsCollapsed = true }
            )
        }

        // Education Quick Tip Overlay Dialog
        if (showInfoDialog) {
            AlertDialog(
                onDismissRequest = { showInfoDialog = false },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Heart",
                            tint = accentColor
                        )
                        Text(
                            text = "心形星尘交互指南",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "欢迎体验物理拟真星尘艺术画布！这款应用深度融合了前置 CameraX 微型流体探测与重力传感器反馈：",
                            color = Color.LightGray,
                            fontSize = 14.sp
                        )
                        Divider(color = Color(0x33FFFFFF))
                        Text(
                            text = "👋 隔空魔法手势交互：\n• 挥动双手：将手掌对准前置摄像头移动，即可隔空投射“虚空磁力重力圈”，让流光粒子随着您的手势完美狂舞！\n• 纯净视觉：彻底去除了繁杂的屏幕滑动触碰，给您最极致、纯粹的隔空触感魔法操作。",
                            color = Color.White,
                            fontSize = 14.sp
                        )
                        Divider(color = Color(0x33FFFFFF))
                        Text(
                            text = "🔬 物理动力学参数微调：\n• 能量阻尼 (Friction)：修改太空星尘的滞空惯性。接近 0.98 时，流动飘逸、回弹轻缓；数值较低时，星河反应沉稳迅速。\n• 强效磁吸 (Attraction)：调整核星对悬空手势的吸扯拉力。\n• 重力感倾：开启重力倾斜后，旋转机身，恒明星云粒子将顺应地球引力方向流散倾覆！",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showInfoDialog = false }) {
                        Text("开启体验", color = accentColor, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = Color(0xFF110C24),
                shape = RoundedCornerShape(24.dp)
            )
        }
    }
}

@Composable
fun StatusIndicator(
    activeParticles: Int,
    isSensorEnabled: Boolean,
    activePoints: Int,
    accentColor: Color,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(30.dp))
            .background(Color(0xE005030E))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(30.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor)
                )
                Text(
                    text = "星尘: $activeParticles",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(14.dp)
                    .background(Color(0x33FFFFFF))
            )

            Text(
                text = if (activePoints > 0) "💡 触摸交互中 ($activePoints)" else "✨ 双击屏幕爆炸",
                color = if (activePoints > 0) accentColor else Color.Gray,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )

            if (isSensorEnabled) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(14.dp)
                        .background(Color(0x33FFFFFF))
                )
                Text(
                    text = "🌀 陀螺仪感知中",
                    color = Color(0xFF00FFCC),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = "Help Guide",
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onInfoClick() }
        )
    }
}

@Composable
fun FloatingSettingsToggle(
    isCollapsed: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FloatingActionButton(
        onClick = onClick,
        containerColor = Color(0xEB130D2E),
        contentColor = Color.White,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .size(54.dp)
    ) {
        Icon(
            imageVector = if (isCollapsed) Icons.Default.Settings else Icons.Default.Favorite,
            contentDescription = "Toggle controls",
            tint = accentColor,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun ControlCenterCard(
    modeSelected: Int,
    onModeChange: (Int) -> Unit,
    paletteSelected: Int,
    onPaletteChange: (Int) -> Unit,
    dampingFactor: Float,
    onDampingChange: (Float) -> Unit,
    pullForce: Float,
    onPullChange: (Float) -> Unit,
    bpmMultiplier: Float,
    onBpmChange: (Float) -> Unit,
    particleCount: Int,
    onCountChange: (Int) -> Unit,
    heartScale: Float,
    onScaleChange: (Float) -> Unit,
    glowEnabled: Boolean,
    onGlowChange: (Boolean) -> Unit,
    sensorEnabled: Boolean,
    onSensorChange: (Boolean) -> Unit,
    airGestureEnabled: Boolean,
    onAirGestureChange: (Boolean) -> Unit,
    activeGestureType: Int,
    onGestureTypeChange: (Int) -> Unit,
    accentColor: Color,
    onTriggerExplode: () -> Unit,
    onResetEngine: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xF2080517)),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(accentColor.copy(alpha = 0.35f), Color.Transparent)
                ),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Highly intuitive and clickable drag & collapse top bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            if (dragAmount.y > 10f) {
                                onCollapse()
                            }
                        }
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onCollapse() }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0x33FFFFFF))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Collapse Panel",
                        tint = accentColor.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "点击或向下滑动收起面板",
                        color = Color.LightGray.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Segmented Header / Modes Selection
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "星尘交互模式 (Interactive Mode)",
                    color = Color.LightGray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf("🧲 磁引心核", "✨ 指尖流转", "🌀 重力轨道")
                    modes.forEachIndexed { index, title ->
                        val isSel = modeSelected == index
                        val bg = if (isSel) accentColor.copy(alpha = 0.18f) else Color(0x33000000)
                        val borderCol = if (isSel) accentColor else Color(0x1AFFFFFF)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .border(1.dp, borderCol, RoundedCornerShape(12.dp))
                                .clickable { onModeChange(index) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (isSel) Color.White else Color.Gray,
                                fontSize = 12.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Palette Theme Color Selection
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "星尘霓虹星环色系 (Color Palettes)",
                    color = Color.LightGray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val palettes = listOf("🎨 极光", "🔥 熔岩", "❄️ 冰蓝", "🌈 炫彩")
                    palettes.forEachIndexed { index, title ->
                        val isSel = paletteSelected == index
                        val bg = if (isSel) accentColor.copy(alpha = 0.18f) else Color(0x33000000)
                        val borderCol = if (isSel) accentColor else Color(0x1AFFFFFF)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .border(1.dp, borderCol, RoundedCornerShape(12.dp))
                                .clickable { onPaletteChange(index) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (isSel) Color.White else Color.Gray,
                                fontSize = 12.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Interactive Gesture Shape / Starburst Structure Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "星核宇宙结构形状 (Interactive Shapes)",
                        color = Color.LightGray,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = if (airGestureEnabled) "📷 隔空感应控形中" else "👆 当前手动预设",
                        color = accentColor.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val shapes = listOf("❤️ 心形", "✌️ 星耶", "✋ 扩张", "✊ 奇点", "🌀 漩涡")
                    shapes.forEachIndexed { index, title ->
                        val isSel = activeGestureType == index
                        val bg = if (isSel) accentColor.copy(alpha = 0.22f) else Color(0x22000000)
                        val borderCol = if (isSel) accentColor else Color(0x13FFFFFF)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg)
                                .border(1.dp, borderCol, RoundedCornerShape(10.dp))
                                .clickable { onGestureTypeChange(index) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (isSel) Color.White else Color.Gray,
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Quick Physics Slider Controls
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Slider 1: Damping Friction (阻尼惯性能量)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "💫 能量阻尼感 (Friction): ${String.format("%.2f", dampingFactor)}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (dampingFactor > 0.96f) "连绵飘逸" else "稳重顺滑",
                            color = accentColor,
                            fontSize = 11.sp
                        )
                    }
                    Slider(
                        value = dampingFactor,
                        onValueChange = onDampingChange,
                        valueRange = 0.82f..0.985f,
                        colors = SliderDefaults.colors(
                            activeTrackColor = accentColor,
                            thumbColor = accentColor
                        )
                    )
                }

                // Slider 2: Attraction pull force (极重拉力强度)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "🧲 引力吸力强度 (Gravity Attraction): ${String.format("%.2f", pullForce)}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Slider(
                        value = pullForce,
                        onValueChange = onPullChange,
                        valueRange = 0.3f..2.5f,
                        colors = SliderDefaults.colors(
                            activeTrackColor = accentColor,
                            thumbColor = accentColor
                        )
                    )
                }

                // Expandable row with secondary features
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Left Column of Sliders
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Slider 3: Pulse BPM rates (Heart Pulsations)
                        Column {
                            Text(
                                text = "💓 星核脉搏频率 (BPM): ${bpmMultiplier.toInt()}",
                                color = Color.White,
                                fontSize = 11.sp
                            )
                            Slider(
                                value = bpmMultiplier,
                                onValueChange = onBpmChange,
                                valueRange = 30f..160f,
                                colors = SliderDefaults.colors(
                                    activeTrackColor = accentColor,
                                    thumbColor = accentColor
                                )
                            )
                        }

                        // Slider 4: Scale Size of the Heart (核星尺度)
                        Column {
                            Text(
                                text = "📏 核星比例 (Heart Scale): ${String.format("%.1f", heartScale)}x",
                                color = Color.White,
                                fontSize = 11.sp
                            )
                            Slider(
                                value = heartScale,
                                onValueChange = onScaleChange,
                                valueRange = 0.6f..1.5f,
                                colors = SliderDefaults.colors(
                                    activeTrackColor = accentColor,
                                    thumbColor = accentColor
                                )
                            )
                        }
                    }

                    // Right Column of Sliders
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Slider 5: Max Particle Limits (星尘数量调节)
                        Column {
                            Text(
                                text = "✨ 密集粒子上限 (Density): $particleCount",
                                color = Color.White,
                                fontSize = 11.sp
                            )
                            Slider(
                                value = particleCount.toFloat(),
                                onValueChange = { onCountChange(it.toInt()) },
                                valueRange = 200f..1500f,
                                colors = SliderDefaults.colors(
                                    activeTrackColor = accentColor,
                                    thumbColor = accentColor
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Beautiful full-width Toggles Card
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "⚙️ 辅助特效与传感器 (Feature Toggles)",
                        color = Color.LightGray,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Glow Option Card
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (glowEnabled) accentColor.copy(alpha = 0.15f) else Color(0x33000000))
                                .border(1.dp, if (glowEnabled) accentColor else Color(0x13FFFFFF), RoundedCornerShape(12.dp))
                                .clickable { onGlowChange(!glowEnabled) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Checkbox(
                                    checked = glowEnabled,
                                    onCheckedChange = onGlowChange,
                                    colors = CheckboxDefaults.colors(checkedColor = accentColor),
                                    modifier = Modifier.scale(0.85f)
                                )
                                Text(
                                    text = "霓虹辉光",
                                    color = if (glowEnabled) Color.White else Color.Gray,
                                    fontSize = 11.sp,
                                    fontWeight = if (glowEnabled) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }

                        // Gravity Sensor Option Card
                        Box(
                            modifier = Modifier
                                .weight(1.0f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sensorEnabled) accentColor.copy(alpha = 0.15f) else Color(0x33000000))
                                .border(1.dp, if (sensorEnabled) accentColor else Color(0x13FFFFFF), RoundedCornerShape(12.dp))
                                .clickable { onSensorChange(!sensorEnabled) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Checkbox(
                                    checked = sensorEnabled,
                                    onCheckedChange = onSensorChange,
                                    colors = CheckboxDefaults.colors(checkedColor = accentColor),
                                    modifier = Modifier.scale(0.85f)
                                )
                                Text(
                                    text = "重力感倾",
                                    color = if (sensorEnabled) Color.White else Color.Gray,
                                    fontSize = 11.sp,
                                    fontWeight = if (sensorEnabled) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }

                        // Air Gesture Option Card
                        Box(
                            modifier = Modifier
                                .weight(1.2f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (airGestureEnabled) accentColor.copy(alpha = 0.18f) else Color(0x33000000))
                                .border(1.dp, if (airGestureEnabled) accentColor else Color(0x13FFFFFF), RoundedCornerShape(12.dp))
                                .clickable { onAirGestureChange(!airGestureEnabled) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Checkbox(
                                    checked = airGestureEnabled,
                                    onCheckedChange = onAirGestureChange,
                                    colors = CheckboxDefaults.colors(checkedColor = accentColor),
                                    modifier = Modifier.scale(0.85f)
                                )
                                Text(
                                    text = "隔空手势 🌟",
                                    color = if (airGestureEnabled) Color.White else Color.Gray,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Divider(color = Color(0x1BFFFFFF))

            // Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onResetEngine,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x38FFFFFF)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "🔄 重塑星核", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onTriggerExplode,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text(text = "🚀 粒子大爆炸!", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
