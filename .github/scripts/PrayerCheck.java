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
        CalculationParameters p = CalculationMethod.valueOf(a[3]).getParameters();
        p.madhab = Madhab.valueOf(a[4]);
        PrayerTimes t = new PrayerTimes(c, date, p);
        SimpleDateFormat f = new SimpleDateFormat("HH:mm");
        f.setTimeZone(TimeZone.getTimeZone(a[5]));
        System.out.println(String.join(" ", f.format(t.fajr), f.format(t.sunrise), f.format(t.dhuhr), f.format(t.asr), f.format(t.maghrib), f.format(t.isha)));
    }
}
