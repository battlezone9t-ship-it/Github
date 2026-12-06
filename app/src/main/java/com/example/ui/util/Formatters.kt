package com.example.ui.util

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatByteSize(bytes: Long): String {
  if (bytes <= 0L) return "0 B"
  val kb = 1024.0
  val mb = kb * 1024.0
  val gb = mb * 1024.0
  return when {
    bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
    bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
    bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
    else -> "$bytes B"
  }
}

fun formatTimestamp(epochMillis: Long): String {
  if (epochMillis <= 0L) return "Never"
  val fmt = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())
  return fmt.format(Date(epochMillis))
}

fun decodeFileImageBitmap(path: String?): ImageBitmap? {
  if (path.isNullOrBlank()) return null
  return runCatching {
    val file = File(path)
    if (!file.exists()) return null
    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
  }.getOrNull()
}

fun decodeBytesImageBitmap(bytes: ByteArray?): ImageBitmap? {
  if (bytes == null || bytes.isEmpty()) return null
  return runCatching {
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
  }.getOrNull()
}
