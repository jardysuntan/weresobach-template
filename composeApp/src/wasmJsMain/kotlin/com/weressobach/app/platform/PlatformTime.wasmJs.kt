package com.weressobach.app.platform

@JsFun("() => Date.now()")
private external fun jsDateNow(): Double

@JsFun("""
() => {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return y + '-' + m + '-' + day;
}
""")
private external fun jsTodayIso(): String

actual fun currentTimeMillis(): Long = jsDateNow().toLong()

actual fun todayLocalIso(): String = jsTodayIso()
