package com.example.platform.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.engine.BankFeeDetector

object AlertNotificationHelper {

    const val CHANNEL_ID = "openfinance_financial_alerts"
    const val EXTRA_OPEN_ROUTE = "openfinance_open_route"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = context.getString(R.string.notification_channel_alerts)
            val desc = context.getString(R.string.notification_channel_alerts_desc)
            val channel = NotificationChannel(
                CHANNEL_ID,
                name,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = desc
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    /** Replaces every rupee figure, such as -₹1,24,500.50 or ₹1.2L, with dots. */
    fun withoutAmounts(text: String): String = text.replace(Regex("""[-−]?₹\s?[\d,]+(?:\.\d+)?(?:\s?(?:Cr|L|K)\b)?"""), "₹•••")

    fun canNotify(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Generates a crisp circular bank-colored badge bitmap for notification large icons. */
    fun createBankBadgeBitmap(bankName: String, sizePx: Int = 128): Bitmap {
        val (label, bgColor) = BankFeeDetector.bankBadgeStyle(bankName)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = sizePx / 2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(radius, radius, radius, bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.045f
        }
        canvas.drawCircle(radius, radius, radius - ringPaint.strokeWidth / 2f, ringPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = when {
                label.length <= 2 -> sizePx * 0.38f
                label.length == 3 -> sizePx * 0.30f
                else -> sizePx * 0.24f
            }
        }
        val baseline = radius - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, radius, baseline, textPaint)
        return bitmap
    }

    // Lint can't see that canNotify checks the permission.
    @android.annotation.SuppressLint("MissingPermission")
    fun showReminderNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        bankBadgeName: String? = null,
        openRoute: String? = null,
        hideAmounts: Boolean = false
    ) {
        if (!canNotify(context)) return
        if (hideAmounts) return showReminderNotification(context, notificationId, withoutAmounts(title), withoutAmounts(body), bankBadgeName, openRoute)
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!openRoute.isNullOrBlank()) putExtra(EXTRA_OPEN_ROUTE, openRoute)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!bankBadgeName.isNullOrBlank()) {
            builder.setLargeIcon(createBankBadgeBitmap(bankBadgeName))
            builder.setColor(BankFeeDetector.bankBadgeStyle(bankBadgeName).second)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }
}
