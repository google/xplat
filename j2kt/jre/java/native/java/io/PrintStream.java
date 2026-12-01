/*
 * Copyright 2006 Google Inc.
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
package java.io;

import java.util.Formatter;
import java.util.Locale;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * See <a
 * href="https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/io/PrintStream.html">the
 * official Java API doc</a> for details.
 */
@NullMarked
public class PrintStream extends FilterOutputStream implements Appendable {

  /** Indicates whether or not this PrintStream has incurred an error. */
  private boolean ioError = false;

  public PrintStream(@Nullable OutputStream out) {
    super(out);
  }

  public PrintStream format(String format, @Nullable Object... args) {
    return format(Locale.getDefault(), format, args);
  }

  public PrintStream format(@Nullable Locale l, String format, @Nullable Object... args) {
    if (out == null) {
      setError();
      return this;
    }
    if (format == null) {
      throw new NullPointerException("format == null");
    }
    new Formatter(this, l).format(format, args);
    return this;
  }

  public PrintStream printf(String format, @Nullable Object... args) {
    return format(format, args);
  }

  public PrintStream printf(@Nullable Locale l, String format, @Nullable Object... args) {
    return format(l, format, args);
  }

  public void print(boolean x) {
    print(String.valueOf(x));
  }

  public void print(char x) {
    print(String.valueOf(x));
  }

  public void print(char[] x) {
    print(new String(x, 0, x.length));
  }

  public void print(double x) {
    print(String.valueOf(x));
  }

  public void print(float x) {
    print(String.valueOf(x));
  }

  public void print(int x) {
    print(String.valueOf(x));
  }

  public void print(long x) {
    print(String.valueOf(x));
  }

  public void print(@Nullable Object x) {
    print(String.valueOf(x));
  }

  public void print(@Nullable String s) {
    if (out == null) {
      setError();
      return;
    }
    if (s == null) {
      print("null");
      return;
    }

    try {
      write(s.getBytes());
    } catch (IOException e) {
      setError();
    }
  }

  public void println() {
    newline();
  }

  public void println(boolean x) {
    println(String.valueOf(x));
  }

  public void println(char x) {
    println(String.valueOf(x));
  }

  public void println(char[] x) {
    println(new String(x, 0, x.length));
  }

  public void println(double x) {
    println(String.valueOf(x));
  }

  public void println(float x) {
    println(String.valueOf(x));
  }

  public void println(int x) {
    println(String.valueOf(x));
  }

  public void println(long x) {
    println(String.valueOf(x));
  }

  public void println(@Nullable Object x) {
    println(String.valueOf(x));
  }

  public void println(@Nullable String s) {
    print(s);
    newline();
  }

  @Override
  public void flush() {
    if (out != null) {
      try {
        out.flush();
        return;
      } catch (IOException e) {
        // Ignored, fall through to setError
      }
    }
    setError();
  }

  @Override
  public void close() {
    flush();
    if (out != null) {
      try {
        out.close();
      } catch (IOException e) {
        setError();
      } finally {
        out = null;
      }
    }
  }

  @Override
  public void write(byte[] buffer, int offset, int length) {
    // Force buffer null check first!
    IOUtils.checkOffsetAndCount(buffer, offset, length);
    if (out == null) {
      setError();
      return;
    }
    try {
      out.write(buffer, offset, length);
    } catch (IOException e) {
      setError();
    }
  }

  @Override
  public void write(int oneByte) {
    if (out == null) {
      setError();
      return;
    }
    try {
      out.write(oneByte);
      int b = oneByte & 0xFF;
      // 0x0A is ASCII newline, 0x15 is EBCDIC newline.
      boolean isNewline = b == 0x0A || b == 0x15;
      if (isNewline) {
        flush();
      }
    } catch (IOException e) {
      setError();
    }
  }

  public boolean checkError() {
    flush();
    return ioError;
  }

  protected void setError() {
    ioError = true;
  }

  protected void clearError() {
    ioError = false;
  }

  private void newline() {
    print('\n');
  }

  @Override
  public PrintStream append(@Nullable CharSequence csq) {
    if (csq == null) {
      print("null");
    } else {
      print(csq.toString());
    }
    return this;
  }

  @Override
  public PrintStream append(@Nullable CharSequence csq, int start, int end) {
    CharSequence cs = (csq == null ? "null" : csq);
    print(cs.subSequence(start, end).toString());
    return this;
  }

  @Override
  public PrintStream append(char c) {
    print(c);
    return this;
  }
}
