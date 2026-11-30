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

import static javaemul.internal.KtNativeUtils.ktNative;

import javaemul.internal.annotations.KtNative;
import org.jspecify.annotations.NullMarked;

/** Platform-backed locale formatting symbols for {@link Formatter}. */
@KtNative
@NullMarked
final class LocaleData {

  final char zeroDigit = ktNative();
  final char decimalSeparator = ktNative();
  final char groupingSeparator = ktNative();
  final String minusSign = ktNative();

  static native LocaleData get(Locale locale);

  private LocaleData() {}
}
