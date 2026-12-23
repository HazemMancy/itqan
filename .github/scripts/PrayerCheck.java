import com.batoulapps.adhan.*;
import com.batoulapps.adhan.data.DateComponents;
import java.text.SimpleDateFormat;
import java.util.*;

/** Prints Adhan's prayer times: args lat lon yyyy-MM-dd method madhab timeZone. Used by prayer-check.py. */
public class PrayerCheck {
    public static void main(String[] a) throws Exception {
        Coordinates c = new Coordinates(Double.parseDouble(a[0]), Double.parseDouble(a[1]));
        String[] d = a[2].split("-");
        DateComponents date = new DateComponents(Integer.parseInt(d[0]), Integer.parseInt(d[1]), Integer.parseInt(d[2]));
        // Methods Adhan 1.2.1 lacks are built from their angles, as the app does (Salah.kt).
        CalculationParameters p = a[3].equals("TURKEY")
                ? new CalculationParameters(18.0, 17.0).withMethodAdjustments(new PrayerAdjustments(0, -7, 5, 4, 7, 0))
                : a[3].equals("SINGAPORE") ? new CalculationParameters(20.0, 18.0)
                : CalculationMethod.valueOf(a[3]).getParameters();
        // As the app: no extra Dhuhr minute for Egypt (the Survey Authority's own timetable has none).
        if (a[3].equals("EGYPTIAN")) p.methodAdjustments = new PrayerAdjustments();
        p.madhab = Madhab.valueOf(a[4]);
        p.highLatitudeRule = HighLatitudeRule.TWILIGHT_ANGLE;
        PrayerTimes t = new PrayerTimes(c, date, p);
        SimpleDateFormat f = new SimpleDateFormat("HH:mm");
        f.setTimeZone(TimeZone.getTimeZone(a[5]));
        System.out.println(String.join(" ", f.format(t.fajr), f.format(t.sunrise), f.format(t.dhuhr), f.format(t.asr), f.format(t.maghrib), f.format(t.isha)));
    }
}
