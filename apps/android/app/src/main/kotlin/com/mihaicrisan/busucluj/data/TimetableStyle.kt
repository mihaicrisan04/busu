package com.mihaicrisan.busucluj.data

/** How a line's page shows its timetable: the wheels alone (1.3), or the wheels over the hour table (classic). */
enum class TimetableStyle {
    WHEELS,
    CLASSIC,
    ;

    companion object {
        val SHIPPING = WHEELS
    }
}
