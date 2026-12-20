package id.aiapkmanager

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ManagerScreen(contentResolver) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManagerScreen(resolver: ContentResolver) {
    var baseUrl by remember { mutableStateOf("https://api.openai.com/v1") }
    var apiKey by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("gpt-4o-mini") }
    var customUploadUrl by remember { mutableStateOf("") }
    var customDownloadUrl by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("Periksa proyek ini dan jelaskan perubahan yang diperlukan.") }
    var status by remember { mutableStateOf("Siap. Pilih APK atau ZIP untuk memulai.") }
    var response by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val client = remember { OkHttpClient.Builder().build() }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedName = resolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) c.getString(i) else null
            } ?: uri.lastPathSegment ?: "file"
            status = "File dipilih: $selectedName"
        }
    }
    val saveZip = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        val req = Request.Builder().url(customDownloadUrl.trim())
                            .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
                            .get().build()
                        client.newCall(req).execute().use { r ->
                            if (!r.isSuccessful) throw IOException("HTTP ${r.code}: ${r.message}")
                            r.body?.bytes() ?: throw IOException("Respons kosong")
                        }
                    }
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    status = "ZIP berhasil disimpan."
                } catch (e: Exception) { status = "Gagal mengunduh: ${e.message}" }
            }
        }
    }

    fun uploadAndAsk() {
        val uri = selectedUri ?: run { status = "Pilih APK atau ZIP terlebih dahulu."; return }
        if (apiKey.isBlank()) { status = "Isi API Key terlebih dahulu."; return }
        if (customUploadUrl.isBlank()) {
            status = "Isi Custom Upload URL. Endpoint upload harus menerima multipart/form-data dengan field 'file' dan 'prompt'."
            return
        }
        busy = true
        status = "Mengirim file..."
        scope.launch {
            try {
                val fileBytes = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("File tidak bisa dibaca")
                }
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                val boundary = "----AIAPKManagerBoundary${System.currentTimeMillis()}"
                val body = buildString {
                    append("--$boundary\r\nContent-Disposition: form-data; name=\"prompt\"\r\n\r\n$prompt\r\n")
                    append("--$boundary\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\n$model\r\n")
                    append("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"${selectedName.replace("\"", "")}\"\r\n")
                    append("Content-Type: $mime\r\n\r\n")
                }.toByteArray() + fileBytes + "\r\n--$boundary--\r\n".toByteArray()

                val result = withContext(Dispatchers.IO) {
                    val req = Request.Builder().url(customUploadUrl.trim())
                        .header("Authorization", "Bearer $apiKey")
                        .header("Content-Type", "multipart/form-data; boundary=$boundary")
                        .post(body.toRequestBody("multipart/form-data; boundary=$boundary".toMediaType()))
                        .build()
                    client.newCall(req).execute().use { r ->
                        val txt = r.body?.string().orEmpty()
                        if (!r.isSuccessful) throw IOException("HTTP ${r.code}: $txt")
                        txt
                    }
                }
                response = result
                status = "Upload selesai. Respons server ditampilkan di bawah."
            } catch (e: Exception) { status = "Gagal: ${e.message}" }
            finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("AI APK Manager", style = MaterialTheme.typography.headlineMedium)
        Text("Kelola APK/ZIP dan hubungkan ke layanan AI melalui endpoint yang kamu tentukan.")
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row { Icon(Icons.Default.Settings, null); Spacer(Modifier.width(8.dp)); Text("Pengaturan AI", style = MaterialTheme.typography.titleLarge) }
                OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("Base URL AI (OpenAI-compatible)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API Key") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(model, { model = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(customUploadUrl, { customUploadUrl = it }, label = { Text("Custom Upload URL (multipart)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(customDownloadUrl, { customDownloadUrl = it }, label = { Text("Custom Download URL (hasil ZIP)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("Base URL + API Key + Model dipakai untuk konfigurasi AI. Upload/download file menggunakan endpoint khusus karena format transfer file berbeda pada tiap penyedia.")
            }
        }
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("File & instruksi", style = MaterialTheme.typography.titleLarge)
                Button(onClick = { pickFile.launch(arrayOf("application/vnd.android.package-archive", "application/zip", "application/octet-stream", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.CloudUpload, null); Spacer(Modifier.width(8.dp)); Text("Pilih APK / ZIP")
                }
                Text(if (selectedName.isBlank()) "Belum ada file dipilih" else "File: $selectedName")
                OutlinedTextField(prompt, { prompt = it }, label = { Text("Instruksi untuk AI") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                Button(onClick = { uploadAndAsk() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("Kirim file ke AI")
                }
                OutlinedButton(onClick = { saveZip.launch("hasil-ai.zip") }, enabled = customDownloadUrl.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp)); Text("Unduh ZIP hasil AI")
                }
            }
        }
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Status", style = MaterialTheme.typography.titleMedium)
                Text(status)
                if (response.isNotBlank()) {
                    Text("Respons upload", style = MaterialTheme.typography.titleMedium)
                    Text(response)
                }
            }
        }
        Text("Keamanan: gunakan HTTPS. API Key hanya disimpan sementara selama aplikasi terbuka; jangan bagikan APK yang berisi kredensial.", style = MaterialTheme.typography.bodySmall)
    }
}
