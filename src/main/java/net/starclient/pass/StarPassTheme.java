package net.starclient.pass;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Map;

/**
 * Defines Star Client's 12 calendar-month Star Pass themes (01.MM.YYYY - DD.MM.YYYY).
 */
public record StarPassTheme(
        Month month,
        String name,
        String subtitle,
        int primaryColor,
        int secondaryColor,
        String mythicCapeId,
        String featuredBadgeId
) {
    private static final DateTimeFormatter DOT_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final Map<Month, StarPassTheme> THEMES = new EnumMap<>(Month.class);

    static {
        reg(Month.JANUARY, "Astral Dawn", "Celestial new-year alignment & violet starlight",
                0xFF818CF8, 0xFF22D3EE, "pass_astral_nova", "badge_cosmic");
        reg(Month.FEBRUARY, "Crimson Bloom", "Ruby rose petals & fiery heartforge",
                0xFFF43F5E, 0xFFFDA4AF, "pass_phantom_eclipse", "badge_heart");
        reg(Month.MARCH, "Verdant Gale", "Spring equinox winds & emerald monoliths",
                0xFF10B981, 0xFF6EE7B7, "pass_astral_nova", "badge_emerald");
        reg(Month.APRIL, "Sakura Drift", "Drifting cherry blossoms under sunlit skies",
                0xFFF472B6, 0xFFFBCFE8, "pass_solstice_flare", "badge_sun");
        reg(Month.MAY, "Sunspire", "Golden sky citadel & radiant solar crests",
                0xFFFBBF24, 0xFFFEF08A, "pass_solstice_flare", "badge_crown");
        reg(Month.JUNE, "Solstice Blaze", "Longest daylight firestorm & amber trails",
                0xFFF97316, 0xFFFDE047, "pass_solstice_flare", "badge_flame");
        reg(Month.JULY, "Tidal Rift", "Deep ocean prism waves & thunderbolts",
                0xFF0EA5E9, 0xFF67E8F9, "pass_astral_nova", "badge_diamond");
        reg(Month.AUGUST, "Solar Eclipse", "Midnight totality & golden corona",
                0xFFA855F7, 0xFFFBBF24, "pass_phantom_eclipse", "badge_moon");
        reg(Month.SEPTEMBER, "Amber Harvest", "Autumn twilight & forged gold sigils",
                0xFFD97706, 0xFFFCD34D, "pass_solstice_flare", "badge_og");
        reg(Month.OCTOBER, "Phantom Hollow", "Spectral dread moon & midnight blades",
                0xFFDC2626, 0xFF9333EA, "pass_phantom_eclipse", "badge_sword");
        reg(Month.NOVEMBER, "Iron Ember", "Frosted steel foundry & glowing embers",
                0xFFEA580C, 0xFF94A3B8, "pass_frostfall_mythic", "badge_shield");
        reg(Month.DECEMBER, "Frostfall", "Winter solstice aurora & crystal frost",
                0xFF38BDF8, 0xFFE0F2FE, "pass_frostfall_mythic", "badge_snowflake");
    }

    private static void reg(Month month, String name, String subtitle,
                            int primaryColor, int secondaryColor,
                            String mythicCapeId, String featuredBadgeId) {
        THEMES.put(month, new StarPassTheme(month, name, subtitle, primaryColor, secondaryColor, mythicCapeId, featuredBadgeId));
    }

    public static StarPassTheme forMonth(Month month) {
        return THEMES.getOrDefault(month, THEMES.get(Month.DECEMBER));
    }

    public static StarPassTheme forYearMonth(YearMonth ym) {
        return forMonth(ym != null ? ym.getMonth() : YearMonth.now().getMonth());
    }

    public static String currentSeasonId() {
        return YearMonth.now().toString(); // e.g., 2026-12
    }

    public static String formatDateRange(YearMonth ym) {
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();
        return start.format(DOT_DATE) + " - " + end.format(DOT_DATE);
    }

    public static String countdownLabel(YearMonth ym) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime endExclusive = ym.atEndOfMonth().plusDays(1).atStartOfDay();
        Duration d = Duration.between(now, endExclusive);
        if (d.isNegative() || d.isZero()) {
            return "Ending soon";
        }
        long totalHours = d.toHours();
        long days = totalHours / 24;
        long hours = totalHours % 24;
        return days + "d " + hours + "h left";
    }
}
