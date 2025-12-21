package com.example.travelupa

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.room.Room
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.travelupa.ui.theme.TravelupaTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MainActivity : ComponentActivity() {
    private lateinit var firestore: FirebaseFirestore
    // [FIX] Variabel storage dihapus agar tidak error
    private lateinit var imageDao: ImageDao

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(this)

        firestore = FirebaseFirestore.getInstance()
        // [FIX] Inisialisasi storage dihapus

        val db = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java, "travelupa-database"
        ).build()
        imageDao = db.imageDao()

        val currentUser = FirebaseAuth.getInstance().currentUser

        setContent {
            TravelupaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.White
                ) {
                    // [FIX] Parameter storage dihapus
                    AppNavigation(currentUser, firestore, imageDao)
                }
            }
        }
    }
}

sealed class Screen(val route: String) {
    object Greeting : Screen("greeting")
    object Login : Screen("login")
    object Register : Screen("register")
    object RekomendasiTempat : Screen("rekomendasi_tempat")
    object DetailTempat : Screen("detail_tempat/{nama}") {
        fun createRoute(nama: String) = "detail_tempat/$nama"
    }
    object Gallery : Screen("gallery")
}

data class TempatWisata(
    val nama: String = "",
    val deskripsi: String = "",
    val gambarUriString: String? = null,
    val gambarResId: Int? = null
)

@Composable
fun AppNavigation(
    currentUser: FirebaseUser?,
    firestore: FirebaseFirestore,
    imageDao: ImageDao
) {
    val navController = rememberNavController()
    val startDestination = if (currentUser != null) Screen.RekomendasiTempat.route else Screen.Greeting.route

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Screen.Greeting.route) {
            GreetingScreen(
                onStart = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Greeting.route) { inclusive = true }
                    }
                }
            )
        }
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.RekomendasiTempat.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onNavigateToRegister = {
                    navController.navigate(Screen.Register.route)
                }
            )
        }
        composable(Screen.Register.route) {
            RegisterScreen(
                onRegisterSuccess = {
                    navController.navigate(Screen.RekomendasiTempat.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onBackToLogin = { navController.popBackStack() }
            )
        }
        composable(Screen.RekomendasiTempat.route) {
            RekomendasiTempatScreen(
                firestore = firestore,
                onBackToLogin = {
                    FirebaseAuth.getInstance().signOut()
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.RekomendasiTempat.route) { inclusive = true }
                    }
                },
                onGallerySelected = {
                    navController.navigate("gallery")
                },
                onItemClick = { nama ->
                    navController.navigate(Screen.DetailTempat.createRoute(nama))
                }
            )
        }
        composable("gallery") {
            GalleryScreen(
                imageDao = imageDao,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Screen.DetailTempat.route,
            arguments = listOf(navArgument("nama") { type = NavType.StringType })
        ) { backStackEntry ->
            val nama = backStackEntry.arguments?.getString("nama")
            DetailTempatScreen(namaTempat = nama, onBack = { navController.popBackStack() })
        }
    }
}

// --- GALLERY SCREEN & CAMERA (Sesuai Bab 9) ---
@Composable
fun GalleryScreen(
    imageDao: ImageDao,
    onBack: () -> Unit
) {
    val images by imageDao.getAllImages().collectAsState(initial = emptyList())
    var showAddImageDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Gallery") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddImageDialog = true },
                backgroundColor = MaterialTheme.colors.primary
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Image")
            }
        }
    ) { paddingValues ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.padding(paddingValues)
        ) {
            items(images) { image ->
                val file = File(image.localPath)
                if (file.exists()) {
                    Image(
                        painter = rememberAsyncImagePainter(file),
                        contentDescription = null,
                        modifier = Modifier
                            .size(100.dp)
                            .padding(4.dp),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }
    }

    if (showAddImageDialog) {
        AddImageDialog(
            onDismiss = { showAddImageDialog = false },
            onImageAdded = { uri ->
                try {
                    val localPath = saveImageLocally(context, uri)
                    val newImage = ImageEntity(localPath = localPath)
                    CoroutineScope(Dispatchers.IO).launch {
                        imageDao.insert(newImage)
                    }
                    showAddImageDialog = false
                } catch (e: Exception) {
                    Log.e("ImageSave", "Failed to save image", e)
                }
            }
        )
    }
}

@Composable
fun AddImageDialog(onDismiss: () -> Unit, onImageAdded: (Uri) -> Unit) {
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? -> imageUri = uri }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        bitmap?.let {
            val uri = saveBitmapToUri(context, it)
            imageUri = uri
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New Image") },
        text = {
            Column {
                imageUri?.let { uri ->
                    Image(
                        painter = rememberAsyncImagePainter(uri),
                        contentDescription = "Selected Image",
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    Button(onClick = { imagePickerLauncher.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("File") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { cameraLauncher.launch(null) }, modifier = Modifier.weight(1f)) { Text("Camera") }
                }
            }
        },
        confirmButton = {
            Button(onClick = { imageUri?.let { onImageAdded(it) } }) { Text("Add") }
        },
        dismissButton = {
            Button(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// --- HELPER FUNCTIONS ---
fun saveBitmapToUri(context: Context, bitmap: Bitmap): Uri {
    val file = File(context.cacheDir, "${UUID.randomUUID()}.jpg")
    val outputStream = FileOutputStream(file)
    bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
    outputStream.close()
    return Uri.fromFile(file)
}

fun saveImageLocally(context: Context, uri: Uri): String {
    val inputStream = context.contentResolver.openInputStream(uri)
    val file = File(context.filesDir, "image_${System.currentTimeMillis()}.jpg")
    inputStream?.use { input ->
        file.outputStream().use { output ->
            input.copyTo(output)
        }
    }
    return file.absolutePath
}

// --- REKOMENDASI SCREEN & DRAWER ---
@Composable
fun RekomendasiTempatScreen(
    firestore: FirebaseFirestore,
    onBackToLogin: (() -> Unit)? = null,
    onGallerySelected: () -> Unit,
    onItemClick: (String) -> Unit
) {
    var daftarTempatWisata by remember { mutableStateOf(listOf<TempatWisata>()) }
    var showTambahDialog by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        firestore.collection("tempat_wisata").addSnapshotListener { snapshot, _ ->
            if (snapshot != null) {
                daftarTempatWisata = snapshot.documents.mapNotNull { it.toObject(TempatWisata::class.java) }
            }
        }
    }

    ModalDrawer(
        drawerState = drawerState,
        drawerContent = {
            Column {
                Text("Menu", style = MaterialTheme.typography.h6, modifier = Modifier.padding(16.dp))
                Divider()
                Text("Gallery", modifier = Modifier.fillMaxWidth().clickable { coroutineScope.launch { drawerState.close(); onGallerySelected() } }.padding(16.dp))
                Text("Logout", modifier = Modifier.fillMaxWidth().clickable { coroutineScope.launch { drawerState.close(); onBackToLogin?.invoke() } }.padding(16.dp), color = Color.Red)
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Rekomendasi Wisata") },
                    navigationIcon = {
                        IconButton(onClick = { coroutineScope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menu", tint = Color.White)
                        }
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(onClick = { showTambahDialog = true }, backgroundColor = MaterialTheme.colors.primary) {
                    Icon(Icons.Filled.Add, contentDescription = "Tambah")
                }
            }
        ) { paddingValues ->
            Column(modifier = Modifier.padding(paddingValues).padding(16.dp)) {
                LazyColumn {
                    items(daftarTempatWisata) { tempat ->
                        TempatItemEditable(
                            tempat = tempat,
                            onDelete = { firestore.collection("tempat_wisata").document(tempat.nama).delete() },
                            onClick = { onItemClick(tempat.nama) }
                        )
                    }
                }
            }
        }
    }

    if (showTambahDialog) {
        TambahTempatWisataDialog(
            firestore = firestore,
            context = context,
            onDismiss = { showTambahDialog = false },
            onTambah = { nama, deskripsi, gambarUri ->
                val uriString = gambarUri
                val dataBaru = TempatWisata(nama, deskripsi, gambarUriString = uriString)
                firestore.collection("tempat_wisata").document(nama).set(dataBaru)
                showTambahDialog = false
            }
        )
    }
}

// --- FUNGSI UI LAINNYA (Register, Detail, Item) ---
// [FIX] Icon mata (Visibility) dihapus dari LoginScreen karena bikin error
@Composable
fun LoginScreen(onLoginSuccess: () -> Unit, onNavigateToRegister: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
        Text("Login", style = MaterialTheme.typography.h4)
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation()
        )

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                if (email.isNotBlank() && password.isNotBlank()) {
                    isLoading = true
                    coroutineScope.launch {
                        try {
                            FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password).await()
                            isLoading = false
                            onLoginSuccess()
                        } catch (e: Exception) {
                            isLoading = false
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            if(isLoading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp)) else Text("Masuk")
        }

        TextButton(onClick = onNavigateToRegister) { Text("Daftar") }
    }
}

@Composable
fun RegisterScreen(onRegisterSuccess: () -> Unit, onBackToLogin: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
        Text("Daftar", style = MaterialTheme.typography.h4)
        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(value = confirm, onValueChange = { confirm = it }, label = { Text("Konfirmasi") }, modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation())
        Button(onClick = {
            if (password == confirm) coroutineScope.launch { try { FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password).await(); onRegisterSuccess() } catch (e: Exception) {} }
        }, modifier = Modifier.fillMaxWidth()) { Text("Daftar") }
        TextButton(onClick = onBackToLogin) { Text("Login") }
    }
}

@Composable
fun GreetingScreen(onStart: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Selamat Datang di Travelupa!", style = MaterialTheme.typography.h4, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onStart) { Text("Mulai") }
        }
    }
}

@Composable
fun DetailTempatScreen(namaTempat: String?, onBack: () -> Unit) {
    val firestore = FirebaseFirestore.getInstance()
    var tempat by remember { mutableStateOf<TempatWisata?>(null) }
    LaunchedEffect(namaTempat) {
        if (namaTempat != null) {
            val doc = firestore.collection("tempat_wisata").document(namaTempat).get().await()
            tempat = doc.toObject(TempatWisata::class.java)
        }
    }
    Scaffold(topBar = { TopAppBar(title = { Text(namaTempat ?: "Detail") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, null, tint = Color.White) } }) }) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            tempat?.let { data ->
                val painter = if (data.gambarUriString != null) { val f = File(data.gambarUriString); if (f.exists()) rememberAsyncImagePainter(f) else painterResource(android.R.drawable.ic_menu_gallery) } else painterResource(android.R.drawable.ic_menu_gallery)
                Image(painter, null, Modifier.fillMaxWidth().height(200.dp), contentScale = ContentScale.Crop)
                Text(data.nama, style = MaterialTheme.typography.h4)
                Text(data.deskripsi)
            }
        }
    }
}

@Composable
fun TempatItemEditable(tempat: TempatWisata, onDelete: () -> Unit, onClick: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth().padding(8.dp).clickable { onClick() }, elevation = 4.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            val painter = if (tempat.gambarUriString != null) { val f = File(tempat.gambarUriString); if (f.exists()) rememberAsyncImagePainter(f) else painterResource(android.R.drawable.ic_menu_gallery) } else painterResource(android.R.drawable.ic_menu_gallery)
            Image(painter, null, Modifier.fillMaxWidth().height(200.dp), contentScale = ContentScale.Crop)
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column { Text(tempat.nama, style = MaterialTheme.typography.h6); Text(tempat.deskripsi) }
                IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, null) }
                DropdownMenu(expanded, { expanded = false }) { DropdownMenuItem({ onDelete(); expanded = false }) { Text("Hapus") } }
            }
        }
    }
}

@Composable
fun TambahTempatWisataDialog(firestore: FirebaseFirestore, context: Context, onDismiss: () -> Unit, onTambah: (String, String, String?) -> Unit) {
    var nama by remember { mutableStateOf("") }
    var deskripsi by remember { mutableStateOf("") }
    var gambarUri by remember { mutableStateOf<Uri?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> gambarUri = uri }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Data") },
        text = {
            Column {
                OutlinedTextField(value = nama, onValueChange = { nama = it }, label = { Text("Nama") })
                OutlinedTextField(value = deskripsi, onValueChange = { deskripsi = it }, label = { Text("Deskripsi") })
                gambarUri?.let { Image(rememberAsyncImagePainter(it), null, Modifier.height(200.dp)) }
                Button({ launcher.launch("image/*") }) { Text("Pilih Gambar") }
            }
        },
        confirmButton = { Button({ if(nama.isNotBlank()) onTambah(nama, deskripsi, gambarUri?.toString()) }) { Text("Simpan") } },
        dismissButton = { Button(onDismiss) { Text("Batal") } }
    )
}