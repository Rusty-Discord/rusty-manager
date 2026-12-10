package dev.dariussbezy.rusty.manager.updatechecker.reciever

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import dev.dariussbezy.rusty.manager.BuildConfig
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.utils.Channels
import dev.dariussbezy.rusty.manager.utils.Intents

class UpdateBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val version = intent.getStringExtra(Intents.Extras.VERSION) ?: return
        val manager = intent.getStringExtra(Intents.Extras.KIND) == Intents.Kinds.MANAGER

        // One notification per kind, replaced by a newer version's.
        val notificationId = if (manager) 2 else 1

        val clickIntent = PendingIntent.getActivity(
            context,
            notificationId,
            context.packageManager.getLaunchIntentForPackage(BuildConfig.APPLICATION_ID)!!.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            PendingIntent.FLAG_IMMUTABLE
        )

        NotificationCompat.Builder(context, Channels.UPDATE).apply {
            setSmallIcon(R.drawable.ic_update)
            if (manager) {
                setContentTitle(context.getString(R.string.title_manager_update_available))
                setContentText(context.getString(R.string.update_description, version))
            } else {
                setContentTitle(context.getString(R.string.title_update_available))
                setContentText(context.getString(R.string.action_tap_to_install, version))
            }
            setContentIntent(clickIntent)
            setAutoCancel(true)
            priority = NotificationCompat.PRIORITY_DEFAULT

            nm.notify(notificationId, build())
        }
    }

}
