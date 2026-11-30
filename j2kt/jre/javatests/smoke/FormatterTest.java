/*
 * Copyright 2024 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package smoke;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.FormatFlagsConversionMismatchException;
import java.util.Formatter;
import java.util.IllegalFormatConversionException;
import java.util.Locale;
import org.junit.Test;

public final class FormatterTest {

  @Test
  public void numberFormat0f_noDot() {
    assertEquals("11", new Formatter().format("%.0f", 11.0).toString());
  }

  @Test
  @SuppressWarnings("nullness") // Testing a null Locale.
  public void upperCaseConversion_nullLocale() {
    assertEquals("ABC", new Formatter((Locale) null).format("%S", "abc").toString());
  }

  @Test
  public void hexFloatConversion() {
    // Zeros and signs.
    assertEquals("0x0.0p0", String.format(Locale.US, "%a", 0.0));
    assertEquals("-0x0.0p0", String.format(Locale.US, "%a", -0.0));
    assertEquals("0x0.000p0", String.format(Locale.US, "%.3a", 0.0));
    assertEquals("-0x0.0p0", String.format(Locale.US, "%.0a", -0.0));
    assertEquals("0X1.0P0", String.format(Locale.US, "%A", 1.0));
    assertEquals("0X1.ABCP0", String.format(Locale.US, "%A", 0x1.abcp0));
    assertEquals("0x1.0p0", String.format(Locale.US, "%#a", 1.0));
    assertEquals("0x1.0000000000000p0", String.format(Locale.US, "%.13a", 1.0));

    // Flags and zero-padding.
    assertEquals("0x000001.0p0", String.format(Locale.US, "%012a", 1.0));
    assertEquals("-0x00001.0p0", String.format(Locale.US, "%012a", -1.0));
    assertEquals("+0x00001.0p0", String.format(Locale.US, "%+012a", 1.0));
    assertEquals(" 0x00001.0p0", String.format(Locale.US, "% 012a", 1.0));
    assertEquals("-0x1.8800p6 ", String.format(Locale.US, "%-12.4a", -98.0f));

    // IEEE-754 half-to-even rounding and carry into exponent.
    assertEquals("0x1.6p0", String.format(Locale.US, "%.1a", 0x1.58p0));
    assertEquals("0x1.6p0", String.format(Locale.US, "%.1a", 0x1.59p0));
    assertEquals("0x1.6p0", String.format(Locale.US, "%.1a", 0x1.68p0));
    assertEquals("0x1.ap0", String.format(Locale.US, "%.1a", 0x1.98p0));
    assertEquals("0x1.ap0", String.format(Locale.US, "%.1a", 0x1.9ffffffffffffp0));
    assertEquals("-0x1.8p6", String.format(Locale.US, "%.0a", -98.0f));
    assertEquals("0x1.0p1", String.format(Locale.US, "%.1a", 0x1.f8p0));
    assertEquals("0x1.00p1", String.format(Locale.US, "%.2a", 0x1.ff8p0));
    assertEquals("-0x1.0p1", String.format(Locale.US, "%.1a", -0x1.ffp0));
    assertEquals("0x1.02p0", String.format(Locale.US, "%.2a", 0x1.018p0));
    assertEquals("0x1.0p1024", String.format(Locale.US, "%.1a", Double.MAX_VALUE));
    assertEquals("0x1.000000000000p1024", String.format(Locale.US, "%.12a", Double.MAX_VALUE));

    // Subnormals and Float widening.
    assertEquals("0x1.0p-149", String.format(Locale.US, "%a", Float.MIN_VALUE));
    assertEquals("0x1.0p-149", String.format(Locale.US, "%.1a", Float.MIN_VALUE));
    assertEquals("0x0.0000000000001p-1022", String.format(Locale.US, "%a", Double.MIN_VALUE));
    assertEquals("0x1.0p-1074", String.format(Locale.US, "%.1a", Double.MIN_VALUE));
    assertEquals("0x1.000000000000p-1074", String.format(Locale.US, "%.12a", Double.MIN_VALUE));
    assertEquals("0x0.0000000000001p-1022", String.format(Locale.US, "%.13a", Double.MIN_VALUE));
    assertEquals("0x0.000000000000100p-1022", String.format(Locale.US, "%.15a", Double.MIN_VALUE));
    assertEquals("0x1.0p-1023", String.format(Locale.US, "%.1a", 0x0.8p-1022));
    assertEquals("0x1.00p-1023", String.format(Locale.US, "%.2a", 0x0.8p-1022));
    assertEquals("0x0.8000000000000p-1022", String.format(Locale.US, "%.13a", 0x0.8p-1022));
    assertEquals("0x1.fp-1067", String.format(Locale.US, "%.1a", 0x0.00000000000f8p-1022));
    assertEquals(
        "0x1.0p-1022",
        String.format(Locale.US, "%.1a", Double.longBitsToDouble(0x000fffffffffffffL)));

    // Special values (including Turkish locale to ensure %A is unlocalized).
    Locale trTr = Locale.forLanguageTag("tr-TR");
    assertEquals("NaN", String.format(Locale.US, "%a", Double.NaN));
    assertEquals("INFINITY", String.format(Locale.US, "%A", Double.POSITIVE_INFINITY));
    assertEquals("INFINITY", String.format(trTr, "%A", Double.POSITIVE_INFINITY));
    assertEquals("-INFINITY", String.format(trTr, "%A", Double.NEGATIVE_INFINITY));
    assertEquals("-Infinity", String.format(Locale.US, "%a", Double.NEGATIVE_INFINITY));
    assertEquals("null", String.format(Locale.US, "%a", (Double) null));
  }

  @Test
  @SuppressWarnings("FormatString") // Intentionally testing invalid %a/%A conversions and flags.
  public void hexFloatConversion_bigDecimal_throws() {
    assertThrows(
        IllegalFormatConversionException.class,
        () -> String.format(Locale.US, "%a", BigDecimal.ONE));
    assertThrows(
        IllegalFormatConversionException.class,
        () -> String.format(Locale.US, "%A", BigDecimal.ONE));
    assertThrows(
        FormatFlagsConversionMismatchException.class, () -> String.format(Locale.US, "%,a", 1.0));
    assertThrows(
        FormatFlagsConversionMismatchException.class, () -> String.format(Locale.US, "%(a", -1.0));
  }

  @Test
  @SuppressWarnings("nullness") // Testing null Locale behavior.
  public void localization_integersAndStrings() {
    Locale deDe = Locale.forLanguageTag("de-DE");
    Locale frFr = Locale.forLanguageTag("fr-FR");
    Locale arEg = Locale.forLanguageTag("ar-EG");
    Locale faIr = Locale.forLanguageTag("fa-IR");
    Locale svSe = Locale.forLanguageTag("sv-SE");
    Locale trTr = Locale.forLanguageTag("tr-TR");

    // Grouping separators across locales.
    assertEquals("1,234,567", String.format(Locale.US, "%,d", 1234567));
    assertEquals("1,234,567", String.format(Locale.forLanguageTag("en-US"), "%,d", 1234567));
    assertEquals("1,234,567", String.format(Locale.ROOT, "%,d", 1234567));
    assertEquals("1,234,567", String.format((Locale) null, "%,d", 1234567));
    assertEquals("1.234.567", String.format(deDe, "%,d", 1234567));
    assertEquals("-1.234.567", String.format(deDe, "%,d", -1234567));
    assertEquals("1\u202f234\u202f567", String.format(frFr, "%,d", 1234567));
    assertEquals("-1\u00a0234\u00a0567", String.format(svSe, "%,d", -1234567));

    // Localized digits and zero-padding for decimal integers (including BigInteger).
    assertEquals("\u0661\u0662\u0663", String.format(arEg, "%d", 123));
    assertEquals("-\u0661\u0662\u0663", String.format(arEg, "%d", -123));
    assertEquals("\u0660\u0660\u0661\u0662\u0663", String.format(arEg, "%05d", 123));
    assertEquals("-\u0660\u0661\u0662\u0663", String.format(arEg, "%05d", -123));
    assertEquals("(\u0660\u0661\u0662\u0663)", String.format(arEg, "%(06d", -123));
    assertEquals(
        "\u0661\u066c\u0662\u0663\u0664\u066c\u0665\u0666\u0667",
        String.format(arEg, "%,d", 1234567));
    assertEquals(
        "-\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669\u0660",
        String.format(arEg, "%d", new BigInteger("-1234567890")));
    assertEquals(
        "\u0661\u066c\u0662\u0663\u0664", String.format(arEg, "%,d", BigInteger.valueOf(1234)));
    assertEquals(
        "\u0660\u0660\u0661\u0662\u0663", String.format(arEg, "%05d", BigInteger.valueOf(123)));
    assertEquals(
        "(\u0660\u0661\u0662\u0663)", String.format(arEg, "%(06d", BigInteger.valueOf(-123)));
    assertEquals("-\u06f1\u066c\u06f2\u06f3\u06f4", String.format(faIr, "%,d", -1234));

    // Non-decimal conversions and strings do not localize digits.
    assertEquals("00000000ff", String.format(arEg, "%010x", 255));
    assertEquals("000377", String.format(arEg, "%06o", 255));
    assertEquals("-0x001.8p0", String.format(arEg, "%010a", -1.5));
    assertEquals("123", String.format(arEg, "%s", "123"));

    // Locale-sensitive uppercase conversion and per-call Locale isolation.
    assertEquals("\u0130", String.format(trTr, "%S", "i"));
    assertEquals("I", String.format(Locale.ROOT, "%S", "i"));
    assertEquals("I", String.format((Locale) null, "%S", "i"));
    Formatter f = new Formatter(deDe);
    f.format("%,d|", 1234);
    f.format(Locale.US, "%,d|", 1234);
    f.format("%,d", 1234);
    assertEquals("1.234|1,234|1.234", f.toString());

    Locale originalLocale = Locale.getDefault();
    try {
      Locale.setDefault(deDe);
      assertEquals("1.234", new Formatter().format("%,d", 1234).toString());
    } finally {
      Locale.setDefault(originalLocale);
    }
  }
}
