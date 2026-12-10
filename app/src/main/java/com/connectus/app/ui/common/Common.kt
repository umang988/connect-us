package com.connectus.app.ui.common

import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun Avatar(name: String, photoPath: String?, size: Dp, modifier: Modifier = Modifier) {
    val file = photoPath?.let { File(it) }?.takeIf { it.exists() }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF6B7C85)),
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        } else {
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "♥",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.42f).sp,
            )
        }
    }
}

fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

object Time {
    fun clock(ctx: Context, ts: Long): String {
        val pattern = if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ts))
    }

    fun sameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    fun dayLabel(ts: Long): String {
        val now = System.currentTimeMillis()
        return when {
            sameDay(ts, now) -> "Today"
            sameDay(ts, now - 86_400_000L) -> "Yesterday"
            now - ts < 6 * 86_400_000L -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(ts))
            else -> SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date(ts))
        }
    }

    fun lastSeen(ctx: Context, ts: Long): String {
        val now = System.currentTimeMillis()
        val time = clock(ctx, ts)
        return when {
            sameDay(ts, now) -> "last seen today at $time"
            sameDay(ts, now - 86_400_000L) -> "last seen yesterday at $time"
            else -> "last seen " + SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ts)) + " at $time"
        }
    }
}
