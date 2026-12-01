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

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.Flushable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.Charset;
import java.util.FormatFlagsConversionMismatchException;
import java.util.Formattable;
import java.util.Formatter;
import java.util.FormatterClosedException;
import java.util.IllegalFormatConversionException;
import java.util.IllegalFormatException;
import java.util.Locale;
import java.util.Random;
import java.util.UnknownFormatFlagsException;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

public final class FormatterTest {

  @Test
  public void numberFormat0f_noDot() {
    assertEquals("11", new Formatter().format("%.0f", 11.0).toString());
  }

  @Test
  @SuppressWarnings("nullness") // Testing a null Locale.
  public void upperCaseConversion_nullLocale() {
    Formatter formatter = new Formatter((Locale) null);
    assertEquals("ABC", formatter.format("%S", "abc").toString());
    assertNull(formatter.locale());
  }

  @Test
  @SuppressWarnings("nullness") // Testing null Locale observed by Formattable.
  public void formattable_observesFormatterLocale() {
    Formattable probe =
        (formatter, flags, width, precision) ->
            formatter.format(
                "loc="
                    + (formatter.locale() == null ? "null" : formatter.locale().toLanguageTag()));
    assertEquals("loc=null", new Formatter((Locale) null).format("%s", probe).toString());
    assertEquals(
        "loc=null", new Formatter((Locale) null).format((Locale) null, "%s", probe).toString());
    assertEquals(
        "loc=null",
        new Formatter(Locale.forLanguageTag("de-DE"))
            .format((Locale) null, "%s", probe)
            .toString());
    assertEquals(
        "loc=de-DE",
        new Formatter(Locale.US).format(Locale.forLanguageTag("de-DE"), "%s", probe).toString());
  }

  @Test
  @SuppressWarnings("nullness") // Testing a null PrintStream.
  public void constructor_nullPrintStream_throwsNpe() {
    assertThrows(NullPointerException.class, () -> new Formatter((PrintStream) null));
  }

  @Test
  public void constructor_outputStreamWithCharsets() throws Exception {
    ByteArrayOutputStream defaultOut = new ByteArrayOutputStream();
    try (Formatter f = new Formatter(defaultOut)) {
      f.format("default %d", 1);
    }
    assertEquals("default 1", new String(defaultOut.toByteArray(), UTF_8));

    ByteArrayOutputStream utf8Out = new ByteArrayOutputStream();
    try (Formatter f = new Formatter(utf8Out, "UTF-8", Locale.US)) {
      f.format("café %d", 42);
      assertEquals(Locale.US, f.locale());
    }
    assertEquals("café 42", new String(utf8Out.toByteArray(), UTF_8));

    ByteArrayOutputStream latin1Out = new ByteArrayOutputStream();
    try (Formatter f = new Formatter(latin1Out, "ISO-8859-1")) {
      f.format("café");
    }
    assertEquals("café", new String(latin1Out.toByteArray(), ISO_8859_1));

    ByteArrayOutputStream asciiOut = new ByteArrayOutputStream();
    try (Formatter f = new Formatter(asciiOut, "us-ascii")) {
      f.format("hello");
    }
    assertEquals("hello", new String(asciiOut.toByteArray(), US_ASCII));

    ByteArrayOutputStream utf8AliasOut = new ByteArrayOutputStream();
    try (Formatter f = new Formatter(utf8AliasOut, "utf8", Locale.US)) {
      f.format("café");
    }
    assertEquals("café", new String(utf8AliasOut.toByteArray(), UTF_8));

    ByteArrayOutputStream latin1AliasOut = new ByteArrayOutputStream();
    try (Formatter f = new Formatter(latin1AliasOut, "iso_8859_1", Locale.US)) {
      f.format("ÄBC");
    }
    assertEquals("ÄBC", new String(latin1AliasOut.toByteArray(), ISO_8859_1));
  }

  @Test
  @SuppressWarnings("nullness") // Testing null arguments to OutputStreamWriter and Formatter.
  public void constructor_outputStreamInvalidCharset_throwsUnsupportedEncoding() {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    assertThrows(UnsupportedEncodingException.class, () -> new Formatter(out, "INVALID-CHARSET"));
    assertThrows(
        UnsupportedEncodingException.class, () -> new Formatter(out, "INVALID-CHARSET", Locale.US));
    assertThrows(
        UnsupportedEncodingException.class, () -> new OutputStreamWriter(out, "INVALID-CHARSET"));
    assertThrows(NullPointerException.class, () -> new Formatter((OutputStream) null));
    assertThrows(NullPointerException.class, () -> new Formatter((OutputStream) null, "UTF-8"));
    assertThrows(
        NullPointerException.class,
        () -> new OutputStreamWriter((OutputStream) null, "INVALID-CHARSET"));
    assertThrows(
        NullPointerException.class,
        () -> new Formatter((OutputStream) null, "INVALID-CHARSET", Locale.US));
  }

  @Test
  public void constructor_fileAndFileName() throws Exception {
    File baseDir =
        new File(
            System.getProperty("java.io.tmpdir") + "/formatter_test_" + new Random().nextInt());
    assertTrue(baseDir.mkdirs());
    File file1 = new File(baseDir, "f1.txt");
    File file2 = new File(baseDir, "f2.txt");
    File file3 = new File(baseDir, "f3.txt");
    File file4 = new File(baseDir, "f4.txt");
    File file5 = new File(baseDir, "f5.txt");
    File file6 = new File(baseDir, "f6.txt");
    File file7 = new File(baseDir, "f7.txt");
    try {
      try (Formatter f = new Formatter(file1)) {
        f.format("file1 %d", 1);
      }
      assertEquals("file1 1", readFile(file1, UTF_8));

      try (Formatter f = new Formatter(file2, "ISO-8859-1")) {
        f.format("ÄBC %d", 2);
      }
      assertEquals("ÄBC 2", readFile(file2, ISO_8859_1));

      try (Formatter f = new Formatter(file3, "UTF-8", Locale.US)) {
        f.format("file3 %s", "ok");
        assertEquals(Locale.US, f.locale());
      }
      assertEquals("file3 ok", readFile(file3, UTF_8));

      try (Formatter f = new Formatter(file4.getPath())) {
        f.format("path1 %d", 4);
      }
      assertEquals("path1 4", readFile(file4, UTF_8));

      try (Formatter f = new Formatter(file5.getPath(), "US-ASCII")) {
        f.format("path2 %d", 5);
      }
      assertEquals("path2 5", readFile(file5, US_ASCII));

      try (Formatter f = new Formatter(file6.getPath(), "UTF-8", null)) {
        f.format("path3 %S", "abc");
        assertNull(f.locale());
      }
      assertEquals("path3 ABC", readFile(file6, UTF_8));

      // Overwriting an existing file truncates its previous content.
      try (Formatter f = new Formatter(file1)) {
        f.format("short");
      }
      assertEquals("short", readFile(file1, UTF_8));

      // Invalid charset on File / fileName constructors throws without creating or truncating
      // files.
      assertThrows(
          UnsupportedEncodingException.class, () -> new Formatter(file7, "INVALID-CHARSET"));
      assertFalse(file7.exists());
      assertThrows(
          UnsupportedEncodingException.class,
          () -> new Formatter(file7.getPath(), "INVALID-CHARSET", Locale.US));
      assertFalse(file7.exists());
      assertThrows(
          UnsupportedEncodingException.class, () -> new Formatter(file1, "INVALID-CHARSET"));
      assertEquals("short", readFile(file1, UTF_8));

      // Non-existent parent directory or directory path throws FileNotFoundException, whereas an
      // invalid charset on a missing parent still fails charset validation first.
      File missingParent = new File(baseDir, "no_such_dir/file.txt");
      assertThrows(
          UnsupportedEncodingException.class,
          () -> new Formatter(missingParent, "INVALID-CHARSET", Locale.US));
      assertThrows(FileNotFoundException.class, () -> new Formatter(missingParent));
      assertThrows(FileNotFoundException.class, () -> new Formatter(missingParent.getPath()));
      assertThrows(FileNotFoundException.class, () -> new Formatter(baseDir));
      assertThrows(FileNotFoundException.class, () -> new Formatter(baseDir, "UTF-8", Locale.US));
    } finally {
      file1.delete();
      file2.delete();
      file3.delete();
      file4.delete();
      file5.delete();
      file6.delete();
      file7.delete();
      baseDir.delete();
    }
  }

  @Test
  public void lifecycle_closeFlushAndIoException() {
    StringBuilder sb = new StringBuilder();
    Formatter f = new Formatter(sb, Locale.US);
    assertSame(sb, f.out());
    assertEquals(Locale.US, f.locale());
    assertNull(f.ioException());
    f.format("hi");
    f.flush();
    assertEquals("hi", f.toString());
    f.close();
    f.close(); // Idempotent.
    assertNull(f.ioException());
    assertThrows(FormatterClosedException.class, () -> f.format("x"));
    assertThrows(FormatterClosedException.class, f::out);
    assertThrows(FormatterClosedException.class, f::locale);
    assertThrows(FormatterClosedException.class, f::flush);
    assertThrows(FormatterClosedException.class, f::toString);

    ByteArrayOutputStream os = new ByteArrayOutputStream();
    try (Formatter buffered = new Formatter(os)) {
      buffered.format("buffered");
      buffered.flush();
      assertEquals("buffered", new String(os.toByteArray(), UTF_8));
    }

    IOException appendEx = new IOException("append");
    IOException flushEx = new IOException("flush");
    IOException closeEx = new IOException("close");
    FailingAppendable failingDest = new FailingAppendable(appendEx, flushEx, closeEx);
    Formatter failing = new Formatter(failingDest, Locale.US);
    failing.format("x");
    assertSame(appendEx, failing.ioException());
    failing.flush();
    assertSame(flushEx, failing.ioException());
    failing.close();
    assertSame(closeEx, failing.ioException());
  }

  @Test
  @SuppressWarnings("nullness") // Testing null argument to UnknownFormatFlagsException.
  public void unknownFormatFlagsException() {
    UnknownFormatFlagsException ex = new UnknownFormatFlagsException("#+");
    assertTrue(ex instanceof IllegalFormatException);
    assertEquals("#+", ex.getFlags());
    assertEquals("Flags = #+", ex.getMessage());
    assertThrows(NullPointerException.class, () -> new UnknownFormatFlagsException(null));
  }

  private static final class FailingAppendable implements Appendable, Flushable, Closeable {
    private final IOException appendEx;
    private final IOException flushEx;
    private final IOException closeEx;

    FailingAppendable(IOException appendEx, IOException flushEx, IOException closeEx) {
      this.appendEx = appendEx;
      this.flushEx = flushEx;
      this.closeEx = closeEx;
    }

    @Override
    public Appendable append(@Nullable CharSequence csq) throws IOException {
      throw appendEx;
    }

    @Override
    public Appendable append(@Nullable CharSequence csq, int start, int end) throws IOException {
      throw appendEx;
    }

    @Override
    public Appendable append(char c) throws IOException {
      throw appendEx;
    }

    @Override
    public void flush() throws IOException {
      throw flushEx;
    }

    @Override
    public void close() throws IOException {
      throw closeEx;
    }
  }

  private static String readFile(File file, Charset charset) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (FileInputStream in = new FileInputStream(file)) {
      byte[] buf = new byte[256];
      int n;
      while ((n = in.read(buf)) != -1) {
        out.write(buf, 0, n);
      }
    }
    return new String(out.toByteArray(), charset);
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
    assertEquals("١٢٣", String.format(arEg, "%d", 123));
    assertEquals("-١٢٣", String.format(arEg, "%d", -123));
    assertEquals("٠٠١٢٣", String.format(arEg, "%05d", 123));
    assertEquals("-٠١٢٣", String.format(arEg, "%05d", -123));
    assertEquals("(٠١٢٣)", String.format(arEg, "%(06d", -123));
    assertEquals("١٬٢٣٤٬٥٦٧", String.format(arEg, "%,d", 1234567));
    assertEquals("-١٢٣٤٥٦٧٨٩٠", String.format(arEg, "%d", new BigInteger("-1234567890")));
    assertEquals("١٬٢٣٤", String.format(arEg, "%,d", BigInteger.valueOf(1234)));
    assertEquals("٠٠١٢٣", String.format(arEg, "%05d", BigInteger.valueOf(123)));
    assertEquals("(٠١٢٣)", String.format(arEg, "%(06d", BigInteger.valueOf(-123)));
    assertEquals("-۱٬۲۳۴", String.format(faIr, "%,d", -1234));

    // Non-decimal conversions and strings do not localize digits.
    assertEquals("00000000ff", String.format(arEg, "%010x", 255));
    assertEquals("000377", String.format(arEg, "%06o", 255));
    assertEquals("-0x001.8p0", String.format(arEg, "%010a", -1.5));
    assertEquals("123", String.format(arEg, "%s", "123"));

    // Locale-sensitive uppercase conversion and per-call Locale isolation.
    assertEquals("İ", String.format(trTr, "%S", "i"));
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

  @Test
  public void fixedFloatConversion() {
    Locale deDe = Locale.forLanguageTag("de-DE");
    Locale frFr = Locale.forLanguageTag("fr-FR");
    Locale arEg = Locale.forLanguageTag("ar-EG");
    Locale svSe = Locale.forLanguageTag("sv-SE");

    // Precision, HALF_UP rounding, and shortest round-trip double conversion.
    assertEquals("11.000000", String.format(Locale.US, "%f", 11.0));
    assertEquals("11", String.format(Locale.US, "%.0f", 11.0));
    assertEquals("11.", String.format(Locale.US, "%#.0f", 11.0));
    assertEquals("3", String.format(Locale.US, "%.0f", 2.5));
    assertEquals("-3", String.format(Locale.US, "%.0f", -2.5));
    assertEquals("0.2", String.format(Locale.US, "%.1f", 0.15));
    assertEquals("-0.2", String.format(Locale.US, "%.1f", -0.15));
    assertEquals("0.10000000000000000000", String.format(Locale.US, "%.20f", 0.1));
    assertEquals("1.230000", String.format(Locale.US, "%f", 1.23f));
    assertEquals("1.23000001907348630000", String.format(Locale.US, "%.20f", 1.23f));

    // Negative zero and tiny negative rounding to -0.00.
    assertEquals("-0.00", String.format(Locale.US, "%.2f", -0.0));
    assertEquals("(0.00)", String.format(Locale.US, "%(.2f", -0.0));
    assertEquals("-0.00", String.format(Locale.US, "%.2f", -0.0001));
    assertEquals("(0.00)", String.format(Locale.US, "%(.2f", -0.0001));

    // Grouping, flags, and localization.
    assertEquals("1,234,567.89", String.format(Locale.US, "%,.2f", 1234567.89));
    assertEquals("1.234,56", String.format(deDe, "%,.2f", 1234.56));
    assertEquals("11,", String.format(deDe, "%#.0f", 11.0));
    assertEquals("-1\u202f234,50", String.format(frFr, "%,.2f", -1234.5));
    assertEquals("-1,500000", String.format(svSe, "%f", -1.5));
    assertEquals("(1,500000)", String.format(svSe, "%(f", -1.5));
    assertEquals("-١٬٢٣٤٫٥٠", String.format(arEg, "%,.2f", -1234.5));
    assertEquals("٠٠٠٠٠٠١٫٢٣", String.format(arEg, "%010.2f", 1.23));
    assertEquals("-٠٠٠٠٠١٫٢٣", String.format(arEg, "%010.2f", -1.23));
    assertEquals("(٠٠٠٠١٫٢٣)", String.format(arEg, "%(010.2f", -1.23));
    assertEquals("+000001.23", String.format(Locale.US, "%+010.2f", 1.23));
    assertEquals(" 000001.23", String.format(Locale.US, "% 010.2f", 1.23));
    assertEquals("1.23      ", String.format(Locale.US, "%-10.2f", 1.23));

    // BigDecimal and special values.
    assertEquals("0.00", String.format(Locale.US, "%.2f", new BigDecimal("1e-400")));
    assertEquals("0.00", String.format(Locale.US, "%.2f", new BigDecimal("1e-1000000")));
    assertEquals("0.00", String.format(Locale.US, "%.2f", new BigDecimal("0E-1000003")));
    assertEquals("0.00", String.format(Locale.US, "%.2f", new BigDecimal("0E+1000000")));
    assertEquals(
        "-12,345,678,901,234,567,890.50",
        String.format(Locale.US, "%,.2f", new BigDecimal("-12345678901234567890.5")));
    assertEquals("NaN", String.format(Locale.US, "%f", Double.NaN));
    assertEquals("Infinity", String.format(Locale.US, "%f", Double.POSITIVE_INFINITY));
    assertEquals("-Infinity", String.format(Locale.US, "%f", Double.NEGATIVE_INFINITY));
    assertEquals("null", String.format(Locale.US, "%f", (Double) null));
  }

  @Test
  public void scientificFloatConversion() {
    Locale deDe = Locale.forLanguageTag("de-DE");
    Locale arEg = Locale.forLanguageTag("ar-EG");

    // Basic, precision, alternate form, HALF_UP rounding, and exponent carry.
    assertEquals("1.234568e+03", String.format(Locale.US, "%e", 1234.5678));
    assertEquals("1.234568E+03", String.format(Locale.US, "%E", 1234.5678));
    assertEquals("1e+00", String.format(Locale.US, "%.0e", 1.0));
    assertEquals("1.e+00", String.format(Locale.US, "%#.0e", 1.0));
    assertEquals("1.00e+01", String.format(Locale.US, "%.2e", 9.999));
    assertEquals("1e+02", String.format(Locale.US, "%.0e", 99.95));
    assertEquals("2e-01", String.format(Locale.US, "%.0e", 0.15));
    assertEquals("9.999999999999995e+14", String.format(Locale.US, "%.15e", 999999999999999.5));
    assertEquals("1.00000000000000e+15", String.format(Locale.US, "%.14e", 999999999999999.5));
    assertEquals("9.999999999999990e-01", String.format(Locale.US, "%.15e", 0.999999999999999));
    assertEquals("9.99999999999999e-01", String.format(Locale.US, "%.14e", 0.999999999999999));
    assertEquals("9.99999999999998e-01", String.format(Locale.US, "%.14e", 0.999999999999998));

    // Zeros, -0.0, and BigDecimal zero scales.
    assertEquals("0.000000e+00", String.format(Locale.US, "%e", 0.0));
    assertEquals("-0.000000e+00", String.format(Locale.US, "%e", -0.0));
    assertEquals("0e+00", String.format(Locale.US, "%.0e", 0.0));
    assertEquals("-0e+00", String.format(Locale.US, "%.0e", -0.0));
    assertEquals("0.000000e+00", String.format(Locale.US, "%e", BigDecimal.ZERO));
    assertEquals("0.000000e-01", String.format(Locale.US, "%e", new BigDecimal("0.0")));
    assertEquals("0.000000e+10", String.format(Locale.US, "%e", new BigDecimal("0E+10")));
    assertEquals("0.000000e-10", String.format(Locale.US, "%e", new BigDecimal("0E-10")));

    // Extremes, Float widening, and arbitrary-precision BigDecimal.
    assertEquals("4.900000e-324", String.format(Locale.US, "%e", Double.MIN_VALUE));
    assertEquals("1.797693e+308", String.format(Locale.US, "%e", Double.MAX_VALUE));
    assertEquals("1.2300000191e+00", String.format(Locale.US, "%.10e", 1.23f));
    assertEquals("5.000000e+999", String.format(Locale.US, "%e", new BigDecimal("5.000E999")));
    assertEquals("-5.000000e+999", String.format(Locale.US, "%e", new BigDecimal("-5.000E999")));
    assertEquals("1.000000e-400", String.format(Locale.US, "%e", new BigDecimal("1e-400")));

    // Flags and localization (ASCII 'e'/'E' even in ar-EG).
    assertEquals("+1.23e+00", String.format(Locale.US, "%+.2e", 1.23));
    assertEquals(" 1.23e+00", String.format(Locale.US, "% .2e", 1.23));
    assertEquals("(1.23e+00)", String.format(Locale.US, "%(.2e", -1.23));
    assertEquals("1,23e+00", String.format(deDe, "%.2e", 1.23));
    assertEquals("٠٠١٫٢٣e+٠٠", String.format(arEg, "%010.2e", 1.23));
    assertEquals("١٫٢٣E+٠٠", String.format(arEg, "%.2E", 1.23));

    // Special values.
    Locale trTr = Locale.forLanguageTag("tr-TR");
    assertEquals("NaN", String.format(Locale.US, "%e", Double.NaN));
    assertEquals("INFINITY", String.format(Locale.US, "%E", Double.POSITIVE_INFINITY));
    assertEquals("INFINITY", String.format(trTr, "%E", Double.POSITIVE_INFINITY));
    assertEquals("-Infinity", String.format(Locale.US, "%e", Double.NEGATIVE_INFINITY));
    assertEquals("null", String.format(Locale.US, "%e", (Double) null));
  }

  @Test
  @SuppressWarnings("FormatString") // Intentionally testing disallowed flags on %e and %g.
  public void decimalFloatConversion_invalidFlags_throws() {
    assertThrows(
        FormatFlagsConversionMismatchException.class, () -> String.format(Locale.US, "%,e", 1.0));
    assertThrows(
        FormatFlagsConversionMismatchException.class, () -> String.format(Locale.US, "%#g", 1.0));
  }

  @Test
  public void generalFloatConversion() {
    Locale deDe = Locale.forLanguageTag("de-DE");
    Locale arEg = Locale.forLanguageTag("ar-EG");

    // Trailing zeros preserved; precision 0 treated as 1.
    assertEquals("1.20000", String.format(Locale.US, "%g", 1.2));
    assertEquals("1.20", String.format(Locale.US, "%.3g", 1.2));
    assertEquals("1234.00", String.format(Locale.US, "%g", 1234.0));
    assertEquals("0.100000", String.format(Locale.US, "%g", 0.1));
    assertEquals("1e+02", String.format(Locale.US, "%.0g", 123.4));
    assertEquals("1E+02", String.format(Locale.US, "%.0G", 123.4));

    // Zeros, -0.0, high precision, and BigDecimal zero scales.
    assertEquals("0.00000", String.format(Locale.US, "%g", 0.0));
    assertEquals("-0.00000", String.format(Locale.US, "%g", -0.0));
    assertEquals("0", String.format(Locale.US, "%.0g", 0.0));
    assertEquals("-0", String.format(Locale.US, "%.0g", -0.0));
    assertEquals("0", String.format(Locale.US, "%.1g", 0.0));
    assertEquals("0.0", String.format(Locale.US, "%.2g", 0.0));
    assertEquals("0.00000000000000", String.format(Locale.US, "%.15g", 0.0));
    assertEquals("0.00000", String.format(Locale.US, "%g", BigDecimal.ZERO));
    assertEquals("0.00000e-01", String.format(Locale.US, "%g", new BigDecimal("0.0")));
    assertEquals("0.00000e-07", String.format(Locale.US, "%g", new BigDecimal("0.0000000")));

    // Fixed vs scientific threshold transitions after rounding.
    assertEquals("0.000100000", String.format(Locale.US, "%g", 0.0001));
    assertEquals("0.000100", String.format(Locale.US, "%.3g", 0.0001));
    assertEquals("0.000100", String.format(Locale.US, "%.3g", 0.00009995));
    assertEquals("9.99e-05", String.format(Locale.US, "%.3g", 0.00009994));
    assertEquals("1e+02", String.format(Locale.US, "%.1g", 99.95));
    assertEquals("1.0e+02", String.format(Locale.US, "%.2g", 99.95));
    assertEquals("100", String.format(Locale.US, "%.3g", 99.95));
    assertEquals("999999", String.format(Locale.US, "%g", 999999.4));
    assertEquals("1.00000e+06", String.format(Locale.US, "%g", 999999.5));
    assertEquals("1.00000e+06", String.format(Locale.US, "%g", 1000000.0));

    // Grouping in fixed branch, no grouping in scientific branch.
    assertEquals("1,235", String.format(Locale.US, "%,.4g", 1234.5));
    assertEquals("123,456", String.format(Locale.US, "%,.6g", 123456.0));
    assertEquals("1.23457e+06", String.format(Locale.US, "%,.6g", 1234567.0));
    assertEquals("1.234,00", String.format(deDe, "%,g", 1234.0));

    // Arbitrary-precision BigDecimal and 15-digit precision boundaries.
    assertEquals("0.999999999999999", String.format(Locale.US, "%.15g", 0.999999999999999));
    assertEquals("0.999999999999998", String.format(Locale.US, "%.15g", 0.999999999999998));
    assertEquals("9.999999999999990e-05", String.format(Locale.US, "%.16g", 0.0000999999999999999));
    assertEquals("1.00000e-400", String.format(Locale.US, "%g", new BigDecimal("1e-400")));
    assertEquals("-1.00000e-400", String.format(Locale.US, "%g", new BigDecimal("-1e-400")));
    assertEquals("5.00000e+999", String.format(Locale.US, "%g", new BigDecimal("5.000E999")));
    assertEquals(
        "1.2345678901234567890",
        String.format(Locale.US, "%.20g", new BigDecimal("1.234567890123456789012345")));

    // Negative values, sign/alignment flags, localization, and special values.
    Locale trTr = Locale.forLanguageTag("tr-TR");
    assertEquals("-123.450", String.format(Locale.US, "%g", -123.45));
    assertEquals("+12.3", String.format(Locale.US, "%+.3g", 12.3));
    assertEquals(" 12.3", String.format(Locale.US, "% .3g", 12.3));
    assertEquals("(12.3)", String.format(Locale.US, "%(.3g", -12.3));
    assertEquals("-12.3   ", String.format(Locale.US, "%-8.3g", -12.3));
    assertEquals("٠٠٠٠٠٠٠١٫٢", String.format(arEg, "%010.2g", 1.23));
    assertEquals("1,23E+06", String.format(deDe, "%.3G", 1234567.0));
    assertEquals("NaN", String.format(Locale.US, "%g", Double.NaN));
    assertEquals("INFINITY", String.format(Locale.US, "%G", Double.POSITIVE_INFINITY));
    assertEquals("INFINITY", String.format(trTr, "%G", Double.POSITIVE_INFINITY));
    assertEquals("-Infinity", String.format(Locale.US, "%g", Double.NEGATIVE_INFINITY));
    assertEquals("null", String.format(Locale.US, "%g", (Double) null));
  }
}
