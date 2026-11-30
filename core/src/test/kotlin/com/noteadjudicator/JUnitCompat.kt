package com.noteadjudicator.testing

/**
 * JUnit 4 argument order on top of kotlin.test.
 *
 * These tests were written against org.junit.Assert, which takes the failure message *first*;
 * kotlin.test takes it *last*. Rather than reorder every call site by hand — and risk quietly
 * swapping an expected value for a message in a suite that currently guards a payout — the
 * migration to Kotlin Multiplatform keeps the call sites untouched and adapts the signatures here.
 */

fun assertTrue(condition: Boolean): Unit = kotlin.test.assertTrue(condition)
fun assertTrue(message: String, condition: Boolean): Unit = kotlin.test.assertTrue(condition, message)

fun assertFalse(condition: Boolean): Unit = kotlin.test.assertFalse(condition)
fun assertFalse(message: String, condition: Boolean): Unit = kotlin.test.assertFalse(condition, message)

fun assertNull(actual: Any?): Unit = kotlin.test.assertNull(actual)
fun assertNull(message: String, actual: Any?): Unit = kotlin.test.assertNull(actual, message)

fun assertNotNull(actual: Any?) { kotlin.test.assertNotNull(actual) }
fun assertNotNull(message: String, actual: Any?) { kotlin.test.assertNotNull(actual, message) }

fun <T> assertEquals(expected: T, actual: T): Unit = kotlin.test.assertEquals(expected, actual)
fun <T> assertEquals(message: String, expected: T, actual: T): Unit =
    kotlin.test.assertEquals(expected, actual, message)

fun assertEquals(expected: Double, actual: Double, delta: Double): Unit =
    kotlin.test.assertEquals(expected, actual, delta)
fun assertEquals(message: String, expected: Double, actual: Double, delta: Double): Unit =
    kotlin.test.assertEquals(expected, actual, delta, message)

fun <T> assertNotEquals(illegal: T, actual: T): Unit = kotlin.test.assertNotEquals(illegal, actual)
fun <T> assertNotEquals(message: String, illegal: T, actual: T): Unit =
    kotlin.test.assertNotEquals(illegal, actual, message)
