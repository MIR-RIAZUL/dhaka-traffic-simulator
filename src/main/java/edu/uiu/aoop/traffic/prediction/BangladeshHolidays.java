package edu.uiu.aoop.traffic.prediction;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Map;
import java.util.Optional;

/**
 * Small embedded Bangladesh public-holiday list used by prediction.
 *
 * <p><b>Source and caveat:</b> fixed-date holidays follow the Bangladesh
 * government public-holiday list as commonly published (e.g. Ministry of
 * Public Administration annual gazette). The list is <b>approximate and must
 * be verified against the current year's gazette</b>: the government revised
 * several holidays in 2025 (e.g. 15 August National Mourning Day and
 * 17 March were removed), so only widely-stable fixed dates are embedded.
 * Eid al-Fitr / Eid al-Adha dates depend on moon sighting and the 2026-2027 dates
 * below are astronomical estimates, marked approximate. Durga Puja (Dashami)
 * 2026 is likewise approximate.
 */
public final class BangladeshHolidays {

    /** Fixed-date holidays that recur every year (month-day -> name). */
    private static final Map<MonthDay, String> FIXED = Map.of(
            MonthDay.of(2, 21), "Shaheed Day (International Mother Language Day)",
            MonthDay.of(3, 26), "Independence Day",
            MonthDay.of(4, 14), "Pohela Boishakh (Bengali New Year)",
            MonthDay.of(5, 1), "May Day",
            MonthDay.of(12, 16), "Victory Day",
            MonthDay.of(12, 25), "Christmas Day");

    /** Year-specific approximate holidays (moon/festival dependent). Verify before relying on them. */
    private static final Map<LocalDate, String> APPROXIMATE = Map.ofEntries(
            Map.entry(LocalDate.of(2026, 3, 20), "Eid al-Fitr (approximate, moon-dependent)"),
            Map.entry(LocalDate.of(2026, 3, 21), "Eid al-Fitr holiday (approximate, moon-dependent)"),
            Map.entry(LocalDate.of(2026, 5, 27), "Eid al-Adha (approximate, moon-dependent)"),
            Map.entry(LocalDate.of(2026, 5, 28), "Eid al-Adha holiday (approximate, moon-dependent)"),
            Map.entry(LocalDate.of(2026, 10, 20), "Durga Puja (Dashami) (approximate)"),
            // 2027 gazette (Ministry of Public Administration, 5 Nov 2026):
            // Eid al-Fitr expected 10 Mar (holidays 8-12 Mar), Eid al-Adha
            // expected 17 May (holidays 15-20 May), Durga Puja Nabami
            // 9 Oct / Bijoya Dashami 10 Oct. Eid days still moon-dependent.
            Map.entry(LocalDate.of(2027, 3, 10), "Eid al-Fitr (approximate, moon-dependent)"),
            Map.entry(LocalDate.of(2027, 3, 11), "Eid al-Fitr holiday (approximate, moon-dependent)"),
            Map.entry(LocalDate.of(2027, 5, 17), "Eid al-Adha (approximate, moon-dependent)"),
            Map.entry(LocalDate.of(2027, 5, 18), "Eid al-Adha holiday (approximate, moon-dependent)"),
            Map.entry(LocalDate.of(2027, 10, 9), "Durga Puja (Maha Nabami)"),
            Map.entry(LocalDate.of(2027, 10, 10), "Durga Puja (Bijoya Dashami)"));

    private BangladeshHolidays() {
    }

    public static Optional<String> holidayName(LocalDate date) {
        if (date == null) {
            return Optional.empty();
        }
        String approximate = APPROXIMATE.get(date);
        if (approximate != null) {
            return Optional.of(approximate);
        }
        return Optional.ofNullable(FIXED.get(MonthDay.from(date)));
    }

    public static boolean isApproximate(LocalDate date) {
        return date != null && APPROXIMATE.containsKey(date);
    }
}
