package com.example.madrasti

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

// For a physical phone, replace this with the server's LAN address.
private const val BASE_URL = "http://127.0.0.1:8000"
private val Navy = Color(0xFF123B70)
private val Blue = Color(0xFF2463A6)
private val Pale = Color(0xFFF3F7FC)
private val client = OkHttpClient()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MadrastiApp() }
    }
}

data class Student(val id: Int, val name: String, val klass: String, val section: String)
data class Grade(val subject: String, val term: String, val score: String, val max: String)

private fun adminLogin(username: String, password: String): String {
    val json = JSONObject().apply {
        put("username", username)
        put("password", password)
    }
    val body = json.toString().toRequestBody(
        "application/json; charset=utf-8".toMediaType()
    )
    val request = Request.Builder()
        .url("$BASE_URL/api/admin/login")
        .post(body)
        .build()

    client.newCall(request).execute().use { response ->
        val result = response.body?.string() ?: "{}"
        if (!response.isSuccessful) {
            throw IllegalStateException("بيانات الدخول غير صحيحة")
        }
        return JSONObject(result).getString("token")
    }
}

@Composable
fun MadrastiApp() {
    var adminToken by remember { mutableStateOf<String?>(null) }
    var showAdminLogin by remember { mutableStateOf(false) }
    var adminUsername by remember { mutableStateOf("") }
    var adminPassword by remember { mutableStateOf("") }
    var adminMessage by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var klass by remember { mutableStateOf("") }
    var students by remember { mutableStateOf(listOf<Student>()) }
    var selected by remember { mutableStateOf<Student?>(null) }
    var grades by remember { mutableStateOf(listOf<Grade>()) }
    var message by remember { mutableStateOf("ابحث عن الطالب باستخدام اسمه وصفه الدراسي") }
    var loading by remember { mutableStateOf(false) }


    MaterialTheme(colorScheme = lightColorScheme(primary = Navy, secondary = Blue, background = Pale)) {
        if (showAdminLogin) {
            AlertDialog(
                onDismissRequest = { showAdminLogin = false },
                title = { Text("دخول الإدارة") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = adminUsername,
                            onValueChange = { adminUsername = it },
                            label = { Text("اسم المستخدم") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = adminPassword,
                            onValueChange = { adminPassword = it },
                            label = { Text("كلمة المرور") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        Text(adminMessage, color = Color.Red)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        adminMessage = "جارٍ التحقق..."
                        kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) {
                            try {
                                val token = adminLogin(adminUsername, adminPassword)
                                withContext(Dispatchers.Main) {
                                    adminToken = token
                                    adminPassword = ""
                                    adminMessage = ""
                                    showAdminLogin = false
                                }
                            } catch (_: Exception) {
                                withContext(Dispatchers.Main) {
                                    adminMessage = "اسم المستخدم أو كلمة المرور غير صحيحة"
                                }
                            }
                        }
                    }) { Text("دخول") }
                },
                dismissButton = {
                    TextButton(onClick = { showAdminLogin = false }) { Text("إلغاء") }
                }
            )
        }

        CompositionLocalProvider(LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Scaffold(containerColor = Pale, topBar = {
                Column(Modifier.fillMaxWidth().background(Navy).padding(horizontal = 22.dp, vertical = 22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.School, null, tint = Color.White, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("مدرستي", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { showAdminLogin = true }) {
                            Text("إدارة الدرجات", color = Color(0xFFDCEBFF), fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("ملف الطالب ونتائجه الدراسية", color = Color(0xFFDCEBFF), fontSize = 14.sp)
                }
            }) { padding ->
                LazyColumn(Modifier.fillMaxSize().padding(padding).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(22.dp)) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("البحث عن طالب", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Navy)
                                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الطالب") },
                                    modifier = Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) })
                                OutlinedTextField(value = klass, onValueChange = { klass = it }, label = { Text("الصف الدراسي (مثال: الثالث المتوسط)") },
                                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                                Button(onClick = {
                                    loading = true; selected = null; grades = emptyList()
                                    message = "جارٍ البحث..."
                                    kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) {
                                        try {
                                            val url = "$BASE_URL/api/students/search?name=${java.net.URLEncoder.encode(name, "UTF-8")}&class_name=${java.net.URLEncoder.encode(klass, "UTF-8")}"
                                            val req = Request.Builder().url(url).build()
                                            val body = client.newCall(req).execute().body?.string() ?: "[]"
                                            val arr = JSONArray(body)
                                            val found = (0 until arr.length()).map { i ->
                                                val o = arr.getJSONObject(i)
                                                Student(o.getInt("id"), o.getString("name"), o.getString("class_name"), o.optString("section"))
                                            }
                                            withContext(Dispatchers.Main) {
                                                students = found; loading = false
                                                message = if (found.isEmpty()) "لم يتم العثور على طالب مطابق" else "اختر الطالب لعرض ملفه"
                                            }
                                        } catch (e: Exception) {
                                            withContext(Dispatchers.Main) { loading = false; message = "تعذر الاتصال بالخادم. تحقق من عنوانه وتشغيله." }
                                        }
                                    }
                                }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp), enabled = !loading && name.isNotBlank() && klass.isNotBlank()) {
                                    if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                    else { Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("عرض النتائج") }
                                }
                                Text(message, color = Color.Gray, fontSize = 13.sp)
                            }
                        }
                    }
                    if (students.isNotEmpty()) {
                        item { Text("نتائج البحث", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Navy) }
                        items(students) { s ->
                            Card(onClick = {
                                selected = s
                                kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) {
                                    try {
                                        val body = client.newCall(Request.Builder().url("$BASE_URL/api/students/${s.id}").build()).execute().body?.string() ?: "{}"
                                        val arr = JSONObject(body).optJSONArray("grades") ?: JSONArray()
                                        val list = (0 until arr.length()).map { i ->
                                            val g = arr.getJSONObject(i)
                                            Grade(g.getString("subject"), g.getString("term"), g.getString("score"), g.getString("max_score"))
                                        }
                                        withContext(Dispatchers.Main) { grades = list }
                                    } catch (_: Exception) { withContext(Dispatchers.Main) { message = "تعذر تحميل الدرجات" } }
                                }
                            }, colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Person, null, tint = Blue)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(s.name, fontWeight = FontWeight.Bold, color = Navy)
                                        Text("${s.klass}  ${s.section}", color = Color.Gray, fontSize = 12.sp)
                                    }
                                    Icon(Icons.Default.ChevronLeft, null, tint = Blue)
                                }
                            }
                        }
                    }
                    selected?.let { s ->
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
                                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                                    Text("الملف الدراسي", color = Blue, fontSize = 13.sp)
                                    Text(s.name, color = Navy, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Text("${s.klass} • ${s.section}", color = Color.Gray)
                                    Spacer(Modifier.height(16.dp))
                                    Text("جدول الدرجات", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Navy)
                                    Spacer(Modifier.height(8.dp))
                                    Row(Modifier.fillMaxWidth().background(Navy).padding(10.dp)) {
                                        Text("المادة", Modifier.weight(1.3f), color = Color.White, fontWeight = FontWeight.Bold)
                                        Text("الفصل", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold)
                                        Text("الدرجة", Modifier.weight(0.8f), color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    if (grades.isEmpty()) Text("لا توجد درجات مسجلة حالياً", Modifier.padding(12.dp), color = Color.Gray)
                                    grades.forEach { g ->
                                        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(g.subject, Modifier.weight(1.3f), color = Navy)
                                            Text(g.term, Modifier.weight(1f), fontSize = 12.sp, color = Color.Gray)
                                            Text("${g.score}/${g.max}", Modifier.weight(0.8f), fontWeight = FontWeight.Bold, color = Blue)
                                        }
                                        HorizontalDivider(color = Pale)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text("© مدرستي • نظام إدارة الدرجات", Modifier.fillMaxWidth().padding(12.dp), color = Color.Gray, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
