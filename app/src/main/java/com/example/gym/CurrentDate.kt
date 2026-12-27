package com.example.gym

import java.time.LocalDate

/** Where the app gets today's date from. Only tests replace it, so they can run on a fixed day. */
internal object CurrentDate {
    @Volatile
    var source: () -> LocalDate = { LocalDate.now() }
}

internal fun currentDate(): LocalDate = CurrentDate.source()
