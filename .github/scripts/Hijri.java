import java.time.LocalDate;
import java.time.chrono.HijrahDate;
import java.time.temporal.ChronoField;

/** Prints the Umm al-Qura date of a civil date (yyyy-MM-dd) as the app's English Today screen writes it: "4 Rajab 1448 AH". */
public class Hijri {
    static final String[] MONTHS = {"Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qa'dah", "Dhu al-Hijjah"};

    public static void main(String[] a) {
        HijrahDate h = HijrahDate.from(LocalDate.parse(a[0]));
        System.out.println(h.get(ChronoField.DAY_OF_MONTH) + " " + MONTHS[h.get(ChronoField.MONTH_OF_YEAR) - 1] + " " + h.get(ChronoField.YEAR) + " AH");
    }
}
