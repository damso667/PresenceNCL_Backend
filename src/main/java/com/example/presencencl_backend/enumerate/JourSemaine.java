package com.example.presencencl_backend.enumerate;

import java.time.DayOfWeek;

/**
 * Jours de la semaine en francais (utilises dans l'API et en base).
 */
public enum JourSemaine {
    LUNDI(DayOfWeek.MONDAY),
    MARDI(DayOfWeek.TUESDAY),
    MERCREDI(DayOfWeek.WEDNESDAY),
    JEUDI(DayOfWeek.THURSDAY),
    VENDREDI(DayOfWeek.FRIDAY),
    SAMEDI(DayOfWeek.SATURDAY),
    DIMANCHE(DayOfWeek.SUNDAY);

    private final DayOfWeek dayOfWeek;

    JourSemaine(DayOfWeek dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public DayOfWeek versDayOfWeek() {
        return dayOfWeek;
    }

    public static JourSemaine depuis(DayOfWeek dayOfWeek) {
        return values()[dayOfWeek.getValue() - 1];
    }
}
