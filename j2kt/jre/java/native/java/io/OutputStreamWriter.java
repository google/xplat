/*
 * Copyright 2020 Google Inc.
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

import static javaemul.internal.InternalPreconditions.checkNotNull;

import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import javaemul.internal.EmulatedCharset;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * See <a
 * href="https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/io/OutputStreamWriter.html">the
 * official Java API doc</a> for details.
 */
@NullMarked
public class OutputStreamWriter extends Writer {

  private final OutputStream out;

  private final Charset charset;

  private char[] surrogateBuffer = new char[2];

  public OutputStreamWriter(OutputStream out) {
    this(out, Charset.defaultCharset());
  }

  public OutputStreamWriter(OutputStream out, String charsetName)
      throws UnsupportedEncodingException {
    this(out, lookupCharset(charsetName));
  }

  public OutputStreamWriter(OutputStream out, Charset charset) {
    this.out = checkNotNull(out);
    this.charset = checkNotNull(charset);
  }

  private static Charset lookupCharset(String charsetName) throws UnsupportedEncodingException {
    try {
      return Charset.forName(charsetName);
    } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
      // TODO(b/592117525): Call initCause(e) once IOException supports initCause on Native.
      throw new UnsupportedEncodingException(charsetName);
    }
  }

  @Override
  public void close() throws IOException {
    if (surrogateBuffer[0] != 0) {
      out.write('?');
    }
    out.close();
  }

  @Override
  public void flush() throws IOException {
    out.flush();
  }

  public @Nullable String getEncoding() {
    return charset.name();
  }

  @Override
  public void write(char[] buffer, int offset, int count) throws IOException {
    IOUtils.checkOffsetAndCount(buffer, offset, count);

    if (count == 0) {
      return;
    }

    // If we have a pending high surrogate, insert it in front of a copy of the buffer
    if (surrogateBuffer[0] != 0) {
      surrogateBuffer[1] = buffer[offset++];
      count--;
      out.write(((EmulatedCharset) charset).getBytes(surrogateBuffer, 0, 2));
      surrogateBuffer[0] = 0;
    }

    // If our data ends in a high surrogate, the low surrogate is missing and we need to remove
    // it from the current conversion.
    if (count > 0 && Character.isHighSurrogate(buffer[count - 1])) {
      surrogateBuffer[0] = buffer[--count];
    }
    byte[] bytes = ((EmulatedCharset) charset).getBytes(buffer, offset, count);
    out.write(bytes, 0, bytes.length);
  }
}
