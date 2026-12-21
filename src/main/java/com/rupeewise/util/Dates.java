package com.rupeewise.util;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

public final class Dates {
    /** The app is built for Indian users, so "today" is always evaluated in IST. */
    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private Dates() {}

    public static LocalDate today() { return LocalDate.now(IST); }

    public static YearMonth currentMonth() { return YearMonth.from(today()); }
}
