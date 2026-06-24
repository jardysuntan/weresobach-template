package com.weressobach.app.platform

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.localTimeZone
import platform.Foundation.timeIntervalSince1970

actual fun currentTimeMillis(): Long =
    (NSDate().timeIntervalSince1970 * 1000).toLong()

actual fun todayLocalIso(): String {
    val f = NSDateFormatter()
    f.dateFormat = "yyyy-MM-dd"
    f.timeZone = NSTimeZone.localTimeZone
    f.locale = NSLocale("en_US_POSIX")
    return f.stringFromDate(NSDate())
}
