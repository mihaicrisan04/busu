package com.mihaicrisan.busucluj.devtools

import androidx.compose.runtime.Composable
import com.mihaicrisan.busucluj.data.TimetableStyle

/** Release builds ship the new timetable. */
@Composable
fun rememberTimetableStyle(): TimetableStyle = TimetableStyle.SHIPPING

/** Release builds hide the hour rail: the drums alone. */
@Composable
fun rememberShowsHourRail(): Boolean = false
