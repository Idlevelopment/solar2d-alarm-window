// Narrows the delivery window of Solar2D's scheduled local notifications (plugin.notifications.v2, Android).
package plugin.alarmWindow;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import com.ansca.corona.CoronaEnvironment;
import com.ansca.corona.notifications.AlarmManagerBroadcastReceiver;
import com.ansca.corona.notifications.NotificationServices;
import com.ansca.corona.notifications.ScheduledNotificationSettings;
import com.naef.jnlua.JavaFunction;
import com.naef.jnlua.LuaState;
import com.naef.jnlua.NamedJavaFunction;

/**
 * Lua API (local alarmWindow = require "plugin.alarmWindow"):
 *   alarmWindow.narrow([windowSeconds]) -> count of scheduled notifications whose alarm was narrowed
 *
 * Why: on Android 13+ without the "Alarms & reminders" permission (SCHEDULE_EXACT_ALARM, not granted by default
 * on Android 14+) Solar2D schedules a notification with the inexact AlarmManager.set(), and Android delivers it
 * anywhere up to 75% of the delay late (a 40 min delay: 40..70 min). This re-arms the same alarm with
 * AlarmManager.setWindow(endTime, windowSeconds), which needs no permission: the notification comes
 * windowSeconds late at most (Android 12+ extends a window shorter than 10 minutes to 10 minutes). Deep Doze
 * and the app standby bucket can still hold it back, as they do for set().
 *
 * The PendingIntent is built exactly as Solar2D's NotificationServices builds it (request code 0, the intent of
 * AlarmManagerBroadcastReceiver.createIntentFrom, FLAG_IMMUTABLE), so AlarmManager replaces Solar2D's alarm
 * instead of adding a second one, and Solar2D's own receiver still posts the notification and cancels it.
 *
 * Nothing is done where Solar2D already schedules an exact alarm (Android 12 and older, or the permission is
 * granted). Call it right after notifications.scheduleNotification; it covers every pending notification, so
 * calling it again does no harm. Errors are logged (tag plugin.alarmWindow) and never raise a Lua error.
 */
public class LuaLoader implements JavaFunction {
	private static final String TAG = "plugin.alarmWindow";
	private static final int DEFAULT_WINDOW_SECONDS = 600;

	@Override
	public int invoke(LuaState L) {
		NamedJavaFunction[] functions = new NamedJavaFunction[] { new NarrowFn() };
		L.register(L.toString(1), functions);
		return 1;
	}

	private static class NarrowFn implements NamedJavaFunction {
		@Override
		public String getName() { return "narrow"; }

		@Override
		public int invoke(LuaState L) {
			int windowSeconds = DEFAULT_WINDOW_SECONDS;
			if (L.isNumber(1)) {
				windowSeconds = Math.max(60, (int) L.toNumber(1));
			}
			int count = 0;
			try {
				count = narrow(windowSeconds * 1000L);
			} catch (Throwable t) {
				Log.w(TAG, "narrow failed", t);
			}
			L.pushInteger(count);
			return 1;
		}
	}

	private static int narrow(long windowMs) {
		if (Build.VERSION.SDK_INT < 33) {
			return 0; // Solar2D uses setExact / setExactAndAllowWhileIdle there
		}
		Context context = CoronaEnvironment.getApplicationContext();
		if (context == null) {
			return 0;
		}
		AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
		if (alarmManager == null || alarmManager.canScheduleExactAlarms()) {
			return 0; // exact already
		}
		long now = System.currentTimeMillis();
		int count = 0;
		NotificationServices services = new NotificationServices(context);
		for (ScheduledNotificationSettings settings : services.fetchScheduledNotifications()) {
			if (settings == null || settings.getEndTime() == null) {
				continue;
			}
			long at = settings.getEndTime().getTime();
			if (at <= now) {
				continue; // due now: Solar2D's alarm fires right away anyway
			}
			Intent intent = AlarmManagerBroadcastReceiver.createIntentFrom(context, settings);
			PendingIntent pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
			alarmManager.setWindow(AlarmManager.RTC_WAKEUP, at, windowMs, pending);
			count++;
		}
		return count;
	}
}
