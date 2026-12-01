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
package java.util;

import static javaemul.internal.InternalPreconditions.checkNotNull;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Pure-Java {@link BigDecimal}-based decimal floating-point formatting ({@code %e}, {@code %f},
 * {@code %g}) for {@link Formatter}.
 */
@NullMarked
final class FormatterDecimal {

  static void formatE(
      StringBuilder result,
      @Nullable Object arg,
      LocaleData localeData,
      int precision,
      boolean alternateForm) {
    formatScientific(
        result, toAbsBigDecimal(arg), isNegativeFloat(arg), localeData, precision, alternateForm);
  }

  static void formatG(
      StringBuilder result,
      @Nullable Object arg,
      LocaleData localeData,
      int precision,
      boolean useGrouping) {
    if (precision == 0) {
      precision = 1;
    }
    boolean isNegative = isNegativeFloat(arg);
    BigDecimal absValue = toAbsBigDecimal(arg);
    if (absValue.signum() == 0) {
      if (absValue.scale() == 0) {
        formatFixed(
            result, BigDecimal.ZERO, isNegative, localeData, precision - 1, useGrouping, false);
      } else {
        formatScientific(result, absValue, isNegative, localeData, precision - 1, false);
      }
      return;
    }
    BigDecimal rounded = absValue.round(new MathContext(precision, RoundingMode.HALF_UP));
    long exp = (long) rounded.precision() - (long) rounded.scale() - 1L;
    if (exp >= -4 && exp < precision) {
      formatFixed(
          result, rounded, isNegative, localeData, precision - 1 - (int) exp, useGrouping, false);
    } else {
      formatScientific(result, rounded, isNegative, localeData, precision - 1, false);
    }
  }

  static void formatF(
      StringBuilder result,
      @Nullable Object arg,
      LocaleData localeData,
      int precision,
      boolean useGrouping,
      boolean alternateForm) {
    formatFixed(
        result,
        toAbsBigDecimal(arg),
        isNegativeFloat(arg),
        localeData,
        precision,
        useGrouping,
        alternateForm);
  }

  private static boolean isNegativeFloat(@Nullable Object arg) {
    if (arg instanceof BigDecimal) {
      return ((BigDecimal) arg).signum() < 0;
    }
    double d = ((Number) checkNotNull(arg)).doubleValue();
    return Double.doubleToLongBits(d) < 0;
  }

  private static BigDecimal toAbsBigDecimal(@Nullable Object arg) {
    if (arg instanceof BigDecimal) {
      return ((BigDecimal) arg).abs();
    }
    double d = ((Number) checkNotNull(arg)).doubleValue();
    if (d == 0.0) {
      return BigDecimal.ZERO;
    }
    return BigDecimal.valueOf(Math.abs(d));
  }

  private static void formatFixed(
      StringBuilder result,
      BigDecimal absValue,
      boolean isNegative,
      LocaleData localeData,
      int precision,
      boolean useGrouping,
      boolean alternateForm) {
    int start = result.length();
    // Avoid huge scale divisions/multiplications for zero BigDecimals with extreme scales or
    // positive values strictly below 0.1 * 10^(-precision) that must round to zero under HALF_UP.
    if (absValue.signum() == 0
        || (long) absValue.scale() - (long) absValue.precision() > (long) precision) {
      absValue = BigDecimal.ZERO;
    }
    BigDecimal scaled = absValue.setScale(precision, RoundingMode.HALF_UP);
    String plain = scaled.toPlainString();
    if (isNegative) {
      result.append('-');
    }
    int dotIndex = plain.indexOf('.');
    String intPart = (dotIndex == -1) ? plain : plain.substring(0, dotIndex);
    if (useGrouping) {
      appendGrouped(result, intPart, localeData.groupingSeparator);
    } else {
      result.append(intPart);
    }
    if (precision > 0) {
      result.append(localeData.decimalSeparator);
      String fracPart = (dotIndex == -1) ? "" : plain.substring(dotIndex + 1);
      result.append(fracPart);
      for (int i = fracPart.length(); i < precision; i++) {
        result.append('0');
      }
    } else if (alternateForm) {
      result.append(localeData.decimalSeparator);
    }
    localizeDigitsInPlace(result, start, localeData.zeroDigit);
  }

  private static void formatScientific(
      StringBuilder result,
      BigDecimal absValue,
      boolean isNegative,
      LocaleData localeData,
      int precision,
      boolean alternateForm) {
    int start = result.length();
    if (isNegative) {
      result.append('-');
    }
    long exp;
    String digits;
    if (absValue.signum() == 0) {
      exp = -(long) absValue.scale();
      digits = "0";
    } else {
      BigDecimal rounded = absValue.round(new MathContext(precision + 1, RoundingMode.HALF_UP));
      exp = (long) rounded.precision() - (long) rounded.scale() - 1L;
      digits = rounded.unscaledValue().toString();
    }
    result.append(digits.charAt(0));
    if (precision > 0) {
      result.append(localeData.decimalSeparator);
      int fracFromDigits = Math.min(digits.length() - 1, precision);
      result.append(digits, 1, 1 + fracFromDigits);
      for (int i = fracFromDigits; i < precision; i++) {
        result.append('0');
      }
    } else if (alternateForm) {
      result.append(localeData.decimalSeparator);
    }
    result.append('e');
    if (exp < 0) {
      result.append('-');
      exp = -exp;
    } else {
      result.append('+');
    }
    if (exp < 10) {
      result.append('0');
    }
    result.append(exp);
    localizeDigitsInPlace(result, start, localeData.zeroDigit);
  }

  private static void appendGrouped(StringBuilder result, String digits, char groupingSeparator) {
    int i = digits.length() % 3;
    if (i == 0) {
      i = 3;
    }
    if (i >= digits.length()) {
      result.append(digits);
      return;
    }
    result.append(digits, 0, i);
    for (; i < digits.length(); i += 3) {
      result.append(groupingSeparator);
      result.append(digits, i, i + 3);
    }
  }

  private static void localizeDigitsInPlace(StringBuilder sb, int start, char zeroDigit) {
    if (zeroDigit == '0') {
      return;
    }
    int offset = zeroDigit - '0';
    for (int i = start; i < sb.length(); i++) {
      char ch = sb.charAt(i);
      if (ch >= '0' && ch <= '9') {
        sb.setCharAt(i, (char) (ch + offset));
      }
    }
  }

  private FormatterDecimal() {}
}
