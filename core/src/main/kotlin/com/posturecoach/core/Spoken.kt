package com.posturecoach.core

/** Text for the voice. Some voices read 24 as "two four", so whole numbers are written out. */
object Spoken {
    private val small = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' ')
    private val tens = "twenty thirty forty fifty sixty seventy eighty ninety".split(' ')

    fun number(n: Int): String = when {
        n < 0 || n > 999 -> "$n"
        n < 20 -> small[n]
        n < 100 -> tens[n / 10 - 2] + if (n % 10 == 0) "" else "-" + small[n % 10]
        else -> small[n / 100] + " hundred" + if (n % 100 == 0) "" else " and " + number(n % 100)
    }

    fun text(s: String) = Regex("(?<![\\d.,])\\d{1,3}(?![\\d]|[.,]\\d)").replace(s) { number(it.value.toInt()) }
}
