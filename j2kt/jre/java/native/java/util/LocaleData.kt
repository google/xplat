/*
 * Copyright 2026 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */
package java.util

import javaemul.lang.J2ktMonitor
import kotlin.synchronized
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle

/**
 * Platform-backed locale formatting symbols for [Formatter], using Apple Foundation's
 * [NSNumberFormatter].
 */
internal class LocaleData
private constructor(val zeroDigit: Char, val decimalSeparator: Char, val groupingSeparator: Char) {
  // Always ASCII '-' to match JVM Formatter across locales (e.g. sv-SE, ar-EG).
  val minusSign: String = "-"

  companion object {
    private const val MAX_CACHE_SIZE = 64

    private val cacheLock = J2ktMonitor()
    private val cache = HashMap<String, LocaleData>()

    private val US_DATA =
      LocaleData(zeroDigit = '0', decimalSeparator = '.', groupingSeparator = ',')

    fun get(locale: Locale): LocaleData {
      if (locale === Locale.US || locale === Locale.ROOT) {
        return US_DATA
      }
      val key = locale.toLanguageTag()
      if (key == "en-US") {
        return US_DATA
      }
      synchronized(cacheLock) {
        cache[key]?.let {
          return it
        }
      }
      val created = create(locale)
      synchronized(cacheLock) {
        cache[key]?.let {
          return it
        }
        if (cache.size >= MAX_CACHE_SIZE) {
          cache.clear()
        }
        cache[key] = created
        return created
      }
    }

    private fun create(locale: Locale): LocaleData {
      val numberFormatter = NSNumberFormatter()
      numberFormatter.locale = locale.nsLocale
      numberFormatter.numberStyle = NSNumberFormatterDecimalStyle
      val zeroDigit = extractSingleBmpChar(numberFormatter.stringFromNumber(NSNumber(int = 0)), '0')
      val decimalSeparator = extractSingleBmpChar(numberFormatter.decimalSeparator, '.')
      val groupingSeparator = extractSingleBmpChar(numberFormatter.groupingSeparator, ',')

      return LocaleData(
        zeroDigit = zeroDigit,
        decimalSeparator = decimalSeparator,
        groupingSeparator = groupingSeparator,
      )
    }

    private fun extractSingleBmpChar(value: String?, fallback: Char): Char {
      val stripped = value?.stripBidiControls() ?: return fallback
      if (stripped.length != 1) {
        return fallback
      }
      val ch = stripped[0]
      return if (ch.isSurrogate()) fallback else ch
    }

    private fun String.stripBidiControls(): String = filterNot { ch ->
      ch == '\u200E' ||
        ch == '\u200F' ||
        ch == '\u061C' ||
        ch in '\u202A'..'\u202E' ||
        ch in '\u2066'..'\u2069' ||
        ch == '\uFEFF'
    }
  }
}
