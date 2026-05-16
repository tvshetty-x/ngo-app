package com.example.paws

import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.paws.ui.theme.PawsTheme
import com.google.mlkit.vision.common.InputImage
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.objects.DetectedObject
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            PawsTheme {
                val context = LocalContext.current
                val prefs = context.getSharedPreferences("app_prefs", MODE_PRIVATE)

                var screen by remember {
                    mutableStateOf(
                        if (!prefs.getBoolean("has_opened", false)) "welcome"
                        else if (!prefs.getBoolean("logged_in", false)) "login"
                        else "home"
                    )
                }

                when (screen) {
                    "welcome" -> WelcomeScreen {
                        prefs.edit { putBoolean("has_opened", true) }
                        screen = if (!prefs.getBoolean("logged_in", false)) "login" else "home"
                    }
                    "login" -> LoginScreen { name ->
                        prefs.edit {
                            putBoolean("logged_in", true)
                            putString("username", name)
                        }
                        screen = "home"
                    }
                    "home" -> HomeScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    var currentTab by remember { mutableStateOf("tasks") }
    var showProfile by remember { mutableStateOf(false) }
    var showCamera by remember { mutableStateOf(false) }
    var activeTask by remember { mutableStateOf("") }

    val context = LocalContext.current
    val prefs = context.getSharedPreferences("app_prefs", MODE_PRIVATE)
    val name = prefs.getString("username", "User") ?: "User"

    var points by remember { mutableIntStateOf(prefs.getInt("points", 0)) }
    var streak by remember { mutableIntStateOf(prefs.getInt("streak", 0)) }

    LaunchedEffect(currentTab, showProfile, showCamera) {
        points = prefs.getInt("points", 0)
        streak = prefs.getInt("streak", 0)
    }

    if (showCamera) {
        PawCareCameraSystem(
            currentTask = activeTask,
            onClose = { showCamera = false }
        )
    } else {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("PawCare", style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(onClick = { showProfile = true }) {
                            Icon(Icons.Default.AccountCircle, contentDescription = "Profile", modifier = Modifier.size(32.dp))
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            },
            bottomBar = {
                NavigationBar {
                    val items = listOf(
                        Triple("tasks", "Tasks", Icons.Default.CheckCircle),
                        Triple("scores", "Scores", Icons.Default.Star),
                        Triple("rewards", "Rewards", Icons.Default.ShoppingCart),
                        Triple("settings", "Settings", Icons.Default.Settings)
                    )
                    items.forEach { (id, label, icon) ->
                        NavigationBarItem(
                            selected = !showProfile && currentTab == id,
                            onClick = {
                                currentTab = id
                                showProfile = false
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                if (showProfile) {
                    ProfileSection(name, points, streak) { showProfile = false }
                } else {
                    when (currentTab) {
                        "tasks" -> TasksSection(onStartTask = { task ->
                            activeTask = task
                            showCamera = true
                        })
                        "scores" -> ScoresSection(points, streak)
                        "rewards" -> RewardsSection(points)
                        "settings" -> SettingsSection()
                    }
                }
            }
        }
    }
}

@Composable
fun TasksSection(onStartTask: (String) -> Unit) {
    val tasks = listOf("waste", "animals", "tree")
    val context = LocalContext.current
    val imagePaths = remember { mutableStateListOf<String>() }

    LaunchedEffect(Unit) {
        val files = context.filesDir.listFiles { _, name -> name.startsWith("img_") }
        files?.sortedByDescending { it.lastModified() }?.take(20)?.forEach {
            imagePaths.add(it.absolutePath)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Active Tasks", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.align(Alignment.Start))
        Spacer(modifier = Modifier.height(16.dp))

        tasks.forEach { task ->
            TaskCard(task, onStartTask)
            Spacer(modifier = Modifier.height(16.dp))
        }

        Spacer(modifier = Modifier.height(32.dp))

        if (imagePaths.isNotEmpty()) {
            Text("📸 Your Recent Proofs", style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.Start))
            Spacer(modifier = Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(imagePaths.reversed()) { path ->
                    Card(shape = MaterialTheme.shapes.medium) {
                        val bitmap = BitmapFactory.decodeFile(path)
                        bitmap?.let {
                            Image(bitmap = it.asImageBitmap(), contentDescription = null, modifier = Modifier.size(150.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TaskCard(task: String, onStartTask: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (task) {
                        "waste" -> "♻️ Waste Collection"
                        "animals" -> "🐾 Feed Animals"
                        "tree" -> "🌱 Plant a Tree"
                        else -> ""
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = when (task) {
                        "waste" -> "Collect litter and dispose correctly."
                        "animals" -> "Help local stray animals find food."
                        "tree" -> "Contribute to a greener planet."
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(onClick = { onStartTask(task) }) {
                Text("Start")
            }
        }
    }
}

@Composable
fun PawCareCameraSystem(
    currentTask: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("app_prefs", MODE_PRIVATE)
    
    var detectedObjects by remember { mutableStateOf<List<DetectedObject>>(emptyList()) }
    var imageWidth by remember { mutableIntStateOf(1) }
    var imageHeight by remember { mutableIntStateOf(1) }
    var imageRotation by remember { mutableIntStateOf(0) }
    var aiFeedback by remember { mutableStateOf("Scanning...") }
    var topLabel by remember { mutableStateOf("") }
    
    val detectedLabels = detectedObjects.flatMap { obj -> obj.labels.map { it.text } }
    var photo1Taken by remember { mutableStateOf(false) }
    var photo2Taken by remember { mutableStateOf(false) }
    var videoTaken by remember { mutableStateOf(false) }

    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isPreviewing by remember { mutableStateOf(false) }
    var captureTrigger by remember { mutableStateOf(false) }

    LaunchedEffect(detectedLabels) {
        if (detectedLabels.isNotEmpty()) topLabel = "AI sees: ${detectedLabels.first()}"
        
        aiFeedback = when (currentTask) {
            "waste" -> {
                val wasteKeywords = listOf("trash", "waste", "plastic", "bottle", "can", "paper", "cup", "wrapper", "bag", "box", "packet", "tin")
                val binKeywords = listOf("bin", "trash can", "container", "box", "receptacle", "wastebasket", "dumpster")
                
                val hasWaste = detectedLabels.any { label -> wasteKeywords.any { label.contains(it, true) } }
                val hasBin = detectedLabels.any { label -> binKeywords.any { label.contains(it, true) } }
                
                if (!photo1Taken) {
                    if (hasWaste) "Waste detected! ♻️ Now find a bin." else "Looking for waste..."
                } else {
                    if (hasBin) "Bin detected! Dispose now. 🗑️" else "Waste collected. Find a bin!"
                }
            }
            "animals" -> {
                val animalKeywords = listOf("dog", "cat", "animal", "pet", "mammal", "vertebrate", "bird")
                val foodKeywords = listOf("food", "bowl", "plate", "dish", "kibble")
                
                val hasAnimal = detectedLabels.any { label -> animalKeywords.any { label.contains(it, true) } }
                val hasFood = detectedLabels.any { label -> foodKeywords.any { label.contains(it, true) } }
                
                if (hasAnimal && hasFood) "Animal & Food detected! 🐾" else if (hasAnimal) "Animal found! Where is the food?" else "Looking for animals..."
            }
            "tree" -> {
                val plantKeywords = listOf("plant", "tree", "soil", "grass", "flower", "leaf", "garden", "forest")
                val hasPlant = detectedLabels.any { label -> plantKeywords.any { label.contains(it, true) } }
                
                if (hasPlant) "Planting site detected! 🌱" else "Looking for a plant or soil..."
            }
            else -> ""
        }

        // Auto-complete logic
        when (currentTask) {
            "waste" -> {
                val wasteKeywords = listOf("trash", "waste", "plastic", "bottle", "can", "paper", "cup", "wrapper", "bag", "box")
                val binKeywords = listOf("bin", "trash can", "container", "box")
                if (!photo1Taken && detectedLabels.any { label -> wasteKeywords.any { label.contains(it, true) } }) {
                    photo1Taken = true
                }
                if (photo1Taken && detectedLabels.any { label -> binKeywords.any { label.contains(it, true) } }) {
                    photo2Taken = true
                }
            }
            "animals" -> {
                val animalKeywords = listOf("dog", "cat", "animal")
                val foodKeywords = listOf("food", "bowl", "plate")
                if (detectedLabels.any { l -> animalKeywords.any { l.contains(it, true) } } &&
                    detectedLabels.any { l -> foodKeywords.any { l.contains(it, true) } }) {
                    videoTaken = true
                }
            }
            "tree" -> {
                if (detectedLabels.any { l -> l.contains("plant", true) || l.contains("tree", true) }) {
                    videoTaken = true
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (isPreviewing && capturedBitmap != null) {
            Image(
                bitmap = capturedBitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                CameraPreview(
                    onObjectsDetected = { objects, width, height, rotation ->
                        if (!isPreviewing) {
                            detectedObjects = objects
                            imageWidth = width
                            imageHeight = height
                            imageRotation = rotation
                        }
                    },
                    onCapture = { bitmap ->
                        capturedBitmap = bitmap
                        isPreviewing = true
                        captureTrigger = false
                    },
                    shouldCapture = captureTrigger
                )
                
                // Bounding Box Overlay
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val isRotated = imageRotation == 90 || imageRotation == 270
                    val logicalWidth = if (isRotated) imageHeight else imageWidth
                    val logicalHeight = if (isRotated) imageWidth else imageHeight
                    
                    val scaleX = size.width / logicalWidth.toFloat()
                    val scaleY = size.height / logicalHeight.toFloat()

                    detectedObjects.forEach { obj ->
                        val rect = obj.boundingBox
                        
                        // Simple transformation assuming portrait and 90deg rotation
                        // For a more robust solution, we'd use a Matrix based on rotationDegrees
                        val left: Float
                        val top: Float
                        val right: Float
                        val bottom: Float

                        if (imageRotation == 90) {
                            left = (imageHeight - rect.bottom) * scaleX
                            top = rect.left * scaleY
                            right = (imageHeight - rect.top) * scaleX
                            bottom = rect.right * scaleY
                        } else {
                            left = rect.left * scaleX
                            top = rect.top * scaleY
                            right = rect.right * scaleX
                            bottom = rect.bottom * scaleY
                        }

                        drawRect(
                            color = Color.Cyan,
                            topLeft = androidx.compose.ui.geometry.Offset(left, top),
                            size = androidx.compose.ui.geometry.Size(right - left, bottom - top),
                            style = Stroke(width = 4f)
                        )
                    }
                }

                // Virtual Pet Buddy
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 120.dp, end = 20.dp)
                        .size(100.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = when {
                                detectedLabels.isNotEmpty() -> "🤩"
                                currentTask == "waste" -> "🧐"
                                else -> "😴"
                            },
                            style = MaterialTheme.typography.displaySmall
                        )
                        Text(
                            text = "Buddy",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 40.dp, start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.background(Color.Black.copy(alpha = 0.3f), CircleShape)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = aiFeedback,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // AI Top Label
        if (!isPreviewing && topLabel.isNotEmpty()) {
            Text(
                text = topLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 110.dp)
            )
        }

        // Bottom Controls
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 40.dp)
        ) {
            if (isPreviewing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Button(onClick = { isPreviewing = false; capturedBitmap = null }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                        Text("Discard")
                    }
                    Button(onClick = {
                        capturedBitmap?.let { saveImage(context, it) }
                        isPreviewing = false
                        capturedBitmap = null
                    }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                        Text("Save Proof")
                    }
                }
            } else {
                val isVerified = when (currentTask) {
                    "waste" -> photo1Taken && photo2Taken
                    "animals", "tree" -> videoTaken
                    else -> false
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isVerified) {
                        Surface(
                            color = Color.Green.copy(alpha = 0.8f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.padding(bottom = 16.dp)
                        ) {
                            Text("Task Verified! ✅", modifier = Modifier.padding(8.dp), color = Color.White)
                        }
                        
                        Button(onClick = {
                            val currentPoints = prefs.getInt("points", 0)
                            val bonus = when(currentTask) { "animals" -> 20; "tree" -> 25; else -> 10 }
                            prefs.edit().putInt("points", currentPoints + bonus).apply()
                            onClose()
                        }) {
                            Text("Finish Task")
                        }
                    } else {
                        // Shutter Button
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .background(Color.White, CircleShape)
                                .padding(4.dp)
                                .background(Color.Black, CircleShape)
                                .padding(2.dp)
                                .background(Color.White, CircleShape)
                                .clickable { captureTrigger = true }
                        )
                    }
                }
            }
        }
    }
}


@Composable
fun ScoresSection(points: Int, streak: Int) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Your Performance", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(30.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            StatItem("⭐ Points", points.toString())
            StatItem("🔥 Streak", "$streak Days")
        }
        Spacer(modifier = Modifier.height(40.dp))
        Text("Keep up the good work! 🌟", color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
fun RewardsSection(points: Int) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Text("Rewards Shop", style = MaterialTheme.typography.headlineMedium)
        Text("Points available: $points", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(20.dp))

        val rewards = listOf(
            "Badge: Nature Protector" to 100,
            "10% Discount at PetShop" to 250,
            "Tree Planting Certificate" to 500
        )

        LazyColumn {
            items(rewards) { (name, cost) ->
                ListItem(
                    headlineContent = { Text(name) },
                    supportingContent = { Text("$cost Points") },
                    trailingContent = {
                        Button(onClick = { }, enabled = points >= cost) { Text("Redeem") }
                    }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun SettingsSection() {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(20.dp))
        ListItem(
            headlineContent = { Text("Notifications") },
            trailingContent = { Switch(checked = true, onCheckedChange = {}) }
        )
        ListItem(
            headlineContent = { Text("Dark Mode") },
            trailingContent = { Switch(checked = false, onCheckedChange = {}) }
        )
        ListItem(
            headlineContent = { Text("App Version") },
            supportingContent = { Text("1.0.0") }
        )
    }
}

@Composable
fun ProfileSection(name: String, points: Int, streak: Int, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(100.dp), tint = MaterialTheme.colorScheme.primary)
        Text(name, style = MaterialTheme.typography.headlineLarge)
        Text("Volunteer Level: Beginner", style = MaterialTheme.typography.bodyMedium)
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Stats Summary", style = MaterialTheme.typography.titleMedium)
                Text("Total Points: $points")
                Text("Current Streak: $streak days")
                Text("Tasks Completed: ${points / 15}") // Estimation
            }
        }

        Spacer(modifier = Modifier.weight(1f))
        
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("Back to Dashboard")
        }
    }
}

@Composable
fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(text = label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun TaskProgress(task: String, p1: Boolean, p2: Boolean, video: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when (task) {
            "animals", "tree" -> {
                StatusChip(label = "Video", isDone = video)
            }
            else -> {
                StatusChip(label = "Collection", isDone = p1)
                Spacer(modifier = Modifier.width(8.dp))
                StatusChip(label = "Disposal", isDone = p2)
            }
        }
    }
}

@Composable
fun StatusChip(label: String, isDone: Boolean) {
    Surface(
        color = if (isDone) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = "${if (isDone) "✅" else "⭕"} $label",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("🌍 Welcome to PawCare")
        Spacer(modifier = Modifier.height(20.dp))
        Text("Do small good things daily 🐾")
        Spacer(modifier = Modifier.height(30.dp))
        Button(onClick = onContinue) {
            Text("Get Started")
        }
    }
}

@Composable
fun LoginScreen(onLogin: (String) -> Unit) {
    var name by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Login")
        Spacer(modifier = Modifier.height(20.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Enter your name") }
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = {
            if (name.isNotBlank()) {
                onLogin(name)
            }
        }) {
            Text("Continue")
        }
    }
}

fun saveImage(context: Context, bitmap: Bitmap): String {
    val filename = "img_${System.currentTimeMillis()}.jpg"
    val file = File(context.filesDir, filename)
    val stream = FileOutputStream(file)
    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, stream)
    stream.flush()
    stream.close()
    return file.absolutePath
}

@Composable
fun CameraPreview(
    onObjectsDetected: (List<DetectedObject>, Int, Int, Int) -> Unit,
    onCapture: (Bitmap) -> Unit,
    shouldCapture: Boolean
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    
    val options = ObjectDetectorOptions.Builder()
        .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
        .enableMultipleObjects()
        .enableClassification()
        .build()
    val objectDetector = remember { ObjectDetection.getClient(options) }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize()
    )

    LaunchedEffect(shouldCapture) {
        if (shouldCapture) {
            previewView.bitmap?.let { onCapture(it) }
        }
    }

    LaunchedEffect(Unit) {
        val cameraProvider = ProcessCameraProvider.getInstance(context).get()
        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }
        
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        analysis.setAnalyzer(
            ContextCompat.getMainExecutor(context)
        ) { imageProxy ->
            @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
            val mediaImage = imageProxy.image
            if (mediaImage != null) {
                val rotation = imageProxy.imageInfo.rotationDegrees
                val image = InputImage.fromMediaImage(mediaImage, rotation)
                objectDetector.process(image)
                    .addOnSuccessListener { objects ->
                        onObjectsDetected(objects, imageProxy.width, imageProxy.height, rotation)
                    }
                    .addOnCompleteListener {
                        imageProxy.close()
                    }
            } else {
                imageProxy.close()
            }
        }

        val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(
            lifecycleOwner,
            cameraSelector,
            preview,
            analysis
        )
    }
}
