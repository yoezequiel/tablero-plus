package com.yoezequiel.moto.ui

import java.text.DateFormat
import java.util.Date
import java.util.Locale

fun km(value: Double?): String = value?.let { String.format(Locale.getDefault(), "%,.1f km", it) } ?: "–"
fun date(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
fun money(value: Double): String = String.format(Locale.getDefault(), "$ %,.0f", value)
