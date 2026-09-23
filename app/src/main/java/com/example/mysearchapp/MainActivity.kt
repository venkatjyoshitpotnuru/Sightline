package com.example.mysearchapp

import android.Manifest
import android.content.ContentUris
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val database by lazy { AppDatabase.getDatabase(this) }
    private val onnxEngine by lazy { OnnxEngine(this) }
    private val tokenizer by lazy { ClipTokenizer(this) }
    private val galleryProcessor by lazy { GalleryProcessor(this, onnxEngine, database) }

    private val viewModel: SearchViewModel by viewModels {
        SearchViewModelFactory(tokenizer, onnxEngine, database)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF09090B))) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    PremiumSearchScreen(viewModel, galleryProcessor)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        onnxEngine.close()
    }
}

data class BatchTier(val label: String, val limit: Int)

@Composable
fun PremiumSearchScreen(viewModel: SearchViewModel, galleryProcessor: GalleryProcessor) {
    var query by remember { mutableStateOf("") }
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val searchError by viewModel.searchError.collectAsState()

    var syncStatus by remember { mutableStateOf("Ready") }
    var syncProgress by remember { mutableFloatStateOf(0f) }
    var isIndexing by remember { mutableStateOf(false) }

    val batchOptions = remember {
        listOf(
            BatchTier("100 Photos", 100),
            BatchTier("250 Photos", 250),
            BatchTier("500 Photos", 500),
            BatchTier("1000 Photos", 1000),
            BatchTier("All Photos", Int.MAX_VALUE)
        )
    }
    var selectedTier by remember { mutableStateOf(batchOptions[0]) }

    var selectedImagePath by remember { mutableStateOf<String?>(null) }
    var syncJob by remember { mutableStateOf<Job?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    fun startSyncProcess(tier: BatchTier) {
        syncJob?.cancel()
        syncJob = coroutineScope.launch {
            try {
                isIndexing = true
                syncStatus = "Scanning media..."
                syncProgress = 0.05f

                val count = galleryProcessor.syncGallery(tier.limit) { processed, total ->
                    withContext(Dispatchers.Main) {
                        val displayTotal = if (tier.limit == Int.MAX_VALUE) total else tier.limit
                        syncStatus = "Indexing: $processed / $displayTotal"
                        syncProgress = if (total > 0) processed.toFloat() / total.toFloat() else 0.05f
                    }
                }

                withContext(Dispatchers.Main) {
                    syncStatus = if (count > 0) "Indexed $count new photos" else "Index up to date"
                    syncProgress = 1f
                }
                delay(1200)
                withContext(Dispatchers.Main) {
                    isIndexing = false
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Log.e("AuraDebug", "Sync crash", e)
                    withContext(Dispatchers.Main) {
                        syncStatus = "Error: ${e.localizedMessage ?: e.javaClass.simpleName}"
                        syncProgress = 1f
                    }
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startSyncProcess(selectedTier)
        } else {
            syncStatus = "Storage permission denied"
            isIndexing = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
    ) {
        // CONTENT LAYER
        if (searchError != null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = searchError!!,
                    color = Color(0xFFEF4444),
                    fontSize = 15.sp,
                    modifier = Modifier.padding(32.dp)
                )
            }
        } else if (searchResults.isEmpty() && query.isBlank()) {
            EmptyStateDisplay()
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(top = 280.dp, bottom = 32.dp, start = 4.dp, end = 4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(searchResults, key = { it.imagePath }) { result ->
                    PremiumImageCard(
                        path = result.imagePath,
                        score = result.score,
                        onClick = { selectedImagePath = result.imagePath }
                    )
                }
            }
        }

        // HEADER BACKGROUND
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF09090B).copy(alpha = 1.0f),
                            Color(0xFF09090B).copy(alpha = 0.95f),
                            Color.Transparent
                        )
                    )
                )
        )

        // HEADER CONTROLS
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                PremiumSearchBar(
                    query = query,
                    isSearching = isSearching,
                    onQueryChange = { text ->
                        query = text
                        viewModel.searchImages(text)
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(batchOptions) { tier ->
                    val isSelected = selectedTier == tier
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isSelected) Color.White else Color(0xFF18181B))
                            .border(1.dp, if (isSelected) Color.White else Color.White.copy(alpha = 0.1f), CircleShape)
                            .clickable {
                                selectedTier = tier
                                permissionLauncher.launch(permission)
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tier.label,
                            color = if (isSelected) Color.Black else Color.Gray,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isIndexing,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .padding(top = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = syncStatus,
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color(0xFFA1A1AA)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { syncProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(CircleShape),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.1f)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = selectedImagePath != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            selectedImagePath?.let { path ->
                FullScreenImageViewer(
                    path = path,
                    onDismiss = { selectedImagePath = null }
                )
            }
        }
    }
}

@Composable
fun PremiumSearchBar(
    query: String,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .shadow(16.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.5f))
            .clip(CircleShape)
            .background(Color(0xFF18181B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), CircleShape)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isSearching) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .width(20.dp)
                        .height(2.dp)
                        .clip(CircleShape),
                    color = Color.White,
                    trackColor = Color.Transparent
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = Color.Gray,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal
                ),
                cursorBrush = SolidColor(Color.White),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { innerTextField ->
                    if (query.isEmpty()) {
                        Text(
                            text = "Describe an image...",
                            color = Color.Gray,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                    innerTextField()
                }
            )
        }
    }
}

@Composable
fun PremiumImageCard(path: String, score: Float = 0f, onClick: () -> Unit) {
    var imageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var isLoaded by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(path) {
        withContext(Dispatchers.IO) {
            try {
                val options = BitmapFactory.Options().apply { inSampleSize = 4 }

                // Fallback to MediaStore Uri if standard file path is blocked by Android 11+
                var bitmap = BitmapFactory.decodeFile(path, options)
                if (bitmap == null) {
                    val cursor = context.contentResolver.query(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.Images.Media._ID),
                        "${MediaStore.Images.Media.DATA} = ?",
                        arrayOf(path),
                        null
                    )
                    cursor?.use {
                        if (it.moveToFirst()) {
                            val id = it.getLong(0)
                            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                            context.contentResolver.openInputStream(uri)?.use { stream ->
                                bitmap = BitmapFactory.decodeStream(stream, null, options)
                            }
                        }
                    }
                }

                imageBitmap = bitmap?.asImageBitmap()
            } catch (e: Exception) {
                Log.e("AuraDebug", "Image load fail", e)
            }
            isLoaded = true
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF18181B))
            .clickable { onClick() }
    ) {
        AnimatedVisibility(
            visible = isLoaded && imageBitmap != null,
            enter = fadeIn(animationSpec = tween(durationMillis = 800))
        ) {
            imageBitmap?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (score > 0f) {
            val percentage = (score.coerceIn(0f, 1f) * 100).roundToInt()
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "$percentage%",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun FullScreenImageViewer(path: String, onDismiss: () -> Unit) {
    var imageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val context = LocalContext.current

    LaunchedEffect(path) {
        withContext(Dispatchers.IO) {
            try {
                val options = BitmapFactory.Options().apply { inSampleSize = 1 }
                var bitmap = BitmapFactory.decodeFile(path, options)
                if (bitmap == null) {
                    val cursor = context.contentResolver.query(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.Images.Media._ID),
                        "${MediaStore.Images.Media.DATA} = ?",
                        arrayOf(path),
                        null
                    )
                    cursor?.use {
                        if (it.moveToFirst()) {
                            val id = it.getLong(0)
                            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                            context.contentResolver.openInputStream(uri)?.use { stream ->
                                bitmap = BitmapFactory.decodeStream(stream, null, options)
                            }
                        }
                    }
                }
                imageBitmap = bitmap?.asImageBitmap()
            } catch (e: Exception) {}
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.98f))
            .clickable(onClick = onDismiss)
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        imageBitmap?.let {
            Image(
                bitmap = it,
                contentDescription = "Full screen image",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close",
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
fun EmptyStateDisplay() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "S I G H T L I N E",
            style = TextStyle(
                fontSize = 32.sp,
                fontWeight = FontWeight.W200,
                letterSpacing = 10.sp,
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, Color(0xFFA1A1AA))
                )
            )
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Neural visual discovery",
            style = MaterialTheme.typography.bodyLarge.copy(
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Light
            ),
            color = Color(0xFF52525B)
        )
    }
}