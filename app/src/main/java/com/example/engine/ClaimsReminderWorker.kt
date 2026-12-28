package com.example.engine

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.SecurePreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class ClaimsReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = SecurePreferences(applicationContext)
        val settings = prefs.settingsFlow.value
        if (!settings.remindersEnabled) return Result.success()

        val db = AppDatabase.getInstance(applicationContext)
        val claims = db.claimDao().getAll()
        val cal = Calendar.getInstance()
        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        val monthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)

        val monthClaims = claims.filter { it.monthKey == monthKey }
        val missingPaOrAmount = monthClaims.count { it.paCode.isBlank() || it.amountClaimed <= 0.0 }
        val unpaid = claims.filter { it.status !in listOf("Paid") && (it.amountClaimed - it.amountPaid) > 0.0 }
        val dueToday = unpaid.filter { it.expectedPaymentDate == todayStr }
        val overdue = unpaid.filter { it.expectedPaymentDate.isNotBlank() && it.expectedPaymentDate < todayStr }

        val messages = mutableListOf<Pair<Int, Pair<String, String>>>()

        when (dayOfMonth) {
            25 -> messages.add(
                1001 to ("Prepare HMO Claims" to "25th reminder: Reconcile visits, reports, and PA codes before month-end submission.")
            )
            28 -> messages.add(
                1002 to ("Submit HMO Claims" to "28th deadline: $missingPaOrAmount claim(s) missing PA code or amount for $monthKey.")
            )
            1 -> messages.add(
                1003 to ("HMO Submission Check" to "1st check: Verify all last-month claims were submitted and acknowledged.")
            )
        }

        if (dueToday.isNotEmpty()) {
            val bal = dueToday.sumOf { (it.amountClaimed - it.amountPaid).coerceAtLeast(0.0) }
            messages.add(
                1004 to ("Payment Expected Today" to "${dueToday.size} claim(s) totaling ${CurrencyFormatter.formatNaira(bal)} due today.")
            )
        }

        if (dayOfWeek == Calendar.MONDAY && overdue.isNotEmpty()) {
            val bal = overdue.sumOf { (it.amountClaimed - it.amountPaid).coerceAtLeast(0.0) }
            messages.add(
                1005 to ("Weekly Unpaid Claims Follow-Up" to "${overdue.size} unpaid/overdue claim(s) totaling ${CurrencyFormatter.formatNaira(bal)}.")
            )
        }

        messages.forEach { (id, content) ->
            ReminderHelper.postNotification(applicationContext, id, content.first, content.second)
        }
        return Result.success()
    }
}

object ReminderHelper {
    const val CHANNEL_ID = "hmo_scribe_claims_reminders"
    private const val WORK_NAME = "hmo_scribe_daily_claims_check"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_claims_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_claims_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun scheduleDailyReminders(context: Context, hour: Int, minute: Int) {
        ensureChannel(context)
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        val initialDelayMs = (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)

        val request = PeriodicWorkRequestBuilder<ClaimsReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelReminders(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    fun postNotification(context: Context, id: Int, title: String, body: String) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(id, notif)
    }
}
