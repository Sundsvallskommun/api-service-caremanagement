package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class NonRedDayCalendar {

	enum EveReading {
		UNDECIDED,
		EVE_IS_RED,
		EVE_IS_NOT_RED
	}

	// Decided: Midsummer Eve is a benefit day. The table's alternative count is kept so the published DMN need not change.
	static final EveReading EVE_READING = EveReading.EVE_IS_NOT_RED;

	record NonRedDays(int count, int alternativeCount) {}

	private NonRedDayCalendar() {}

	static NonRedDays nonRedDays(final YearMonth month) {
		return nonRedDays(month, EVE_READING);
	}

	static NonRedDays nonRedDays(final YearMonth month, final EveReading reading) {
		final var eveOrdinary = count(month, false);
		final var eveRed = count(month, true);
		return switch (reading) {
			case EVE_IS_RED -> new NonRedDays(eveRed, eveRed);
			case EVE_IS_NOT_RED -> new NonRedDays(eveOrdinary, eveOrdinary);
			case UNDECIDED -> new NonRedDays(eveOrdinary, eveRed);
		};
	}

	// Saturdays are red: the benefits are paid for at most five days a week (förordning 2017:819, 10 kap. 6 §). The
	// eves are ordinary days by the business's decision.
	private static int count(final YearMonth month, final boolean eveRed) {
		final var holidays = publicHolidays(month.getYear());
		final Set<LocalDate> eves;
		if (eveRed) {
			eves = Set.of(midsummerEve(month.getYear()));
		} else {
			eves = Set.of();
		}
		return (int) month.atDay(1).datesUntil(month.atEndOfMonth().plusDays(1))
			.filter(date -> !date.getDayOfWeek().equals(DayOfWeek.SATURDAY) && !date.getDayOfWeek().equals(DayOfWeek.SUNDAY))
			.filter(date -> !holidays.contains(date))
			.filter(date -> !eves.contains(date))
			.count();
	}

	// The office calendar, not the benefit day count: Midsummer, Christmas and New Year's Eve are days off here.
	static LocalDate plusWorkingDays(final LocalDate from, final int workingDays) {
		var date = from;
		var remaining = workingDays;
		while (remaining > 0) {
			date = date.plusDays(1);
			if (isWorkingDay(date)) {
				remaining--;
			}
		}
		return date;
	}

	private static boolean isWorkingDay(final LocalDate date) {
		final var year = date.getYear();
		return !date.getDayOfWeek().equals(DayOfWeek.SATURDAY)
			&& !date.getDayOfWeek().equals(DayOfWeek.SUNDAY)
			&& !publicHolidays(year).contains(date)
			&& !date.equals(midsummerEve(year))
			&& !date.equals(LocalDate.of(year, 12, 24))
			&& !date.equals(LocalDate.of(year, 12, 31));
	}

	// The public holidays of lag (1989:253). Collected into a set, not Set.of: two can coincide (Ascension Day on 1 May
	// in 2008).
	static Set<LocalDate> publicHolidays(final int year) {
		final var easter = easterSunday(year);
		return Stream.of(
			LocalDate.of(year, 1, 1),
			LocalDate.of(year, 1, 6),
			easter.minusDays(2),
			easter,
			easter.plusDays(1),
			LocalDate.of(year, 5, 1),
			easter.plusDays(39),
			easter.plusDays(49),
			LocalDate.of(year, 6, 6),
			midsummerDay(year),
			LocalDate.of(year, 10, 31).with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)),
			LocalDate.of(year, 12, 25),
			LocalDate.of(year, 12, 26))
			.collect(Collectors.toUnmodifiableSet());
	}

	static LocalDate midsummerEve(final int year) {
		return midsummerDay(year).minusDays(1);
	}

	private static LocalDate midsummerDay(final int year) {
		return LocalDate.of(year, 6, 20).with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
	}

	// Anonymous Gregorian algorithm (Meeus/Jones/Butcher).
	static LocalDate easterSunday(final int year) {
		final var a = year % 19;
		final var b = year / 100;
		final var c = year % 100;
		final var d = b / 4;
		final var e = b % 4;
		final var f = (b + 8) / 25;
		final var g = (b - f + 1) / 3;
		final var h = ((19 * a) + b - d - g + 15) % 30;
		final var i = c / 4;
		final var k = c % 4;
		final var l = (32 + (2 * e) + (2 * i) - h - k) % 7;
		final var m = (a + (11 * h) + (22 * l)) / 451;
		final var month = (h + l - (7 * m) + 114) / 31;
		final var day = ((h + l - (7 * m) + 114) % 31) + 1;
		return LocalDate.of(year, month, day);
	}
}
