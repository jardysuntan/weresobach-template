package com.weressobach.app.platform

/** Returns current time in milliseconds since Unix epoch (UTC). */
expect fun currentTimeMillis(): Long

/** Today's date in the device's local timezone, formatted YYYY-MM-DD.
 *  Used for stamping drink-count rows with the day they were recorded. */
expect fun todayLocalIso(): String
