/*
 * Copyright 2022 Google Inc.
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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.BitSet;
import org.junit.Test;

/** Smoke test for BitSet. */
public final class BitSetTest {

  @Test
  public void testBitSets() {
    BitSet bitset = new BitSet();
    bitset.set(100, true);
    
    assertTrue(bitset.get(100));
    assertTrue(!bitset.get(101));
    assertTrue(!bitset.get(99));

    assertTrue(bitset instanceof Cloneable);
  }

  @Test
  public void testClearRangeBeyondLength() {
    BitSet bitset = new BitSet();
    bitset.set(5);
    bitset.set(200);
    bitset.clear(200);
    bitset.clear(64, 1000);
    assertTrue(bitset.get(5));
    assertEquals(1, bitset.cardinality());

    BitSet presized = new BitSet(200);
    presized.set(5);
    presized.clear(64, 1000);
    assertTrue(presized.get(5));
    assertEquals(1, presized.cardinality());

    presized.clear(10, 1000);
    assertTrue(presized.get(5));
    assertEquals(1, presized.cardinality());

    BitSet empty = new BitSet(200);
    empty.clear(64, 1000);
    assertTrue(empty.isEmpty());
    assertFalse(empty.get(5));
  }

  @Test
  public void testGetRangeAcrossWordBoundaries() {
    // Check representative word-boundary from offsets against all to offsets on an all-ones set
    // across 3+ 32-bit words, including cases where bitOffset(to) <= bitOffset(from) and exact
    // word boundaries.
    int[] fromOffsets = {0, 1, 5, 31, 32, 33, 63, 64};
    BitSet fullSet = new BitSet();
    fullSet.set(0, 97);
    for (int from : fromOffsets) {
      for (int to = from; to <= 96; to++) {
        BitSet slice = fullSet.get(from, to);
        assertEquals(to - from, slice.cardinality());
        assertEquals(to - from, slice.length());
        assertFalse(slice.get(to - from));
      }
    }

    // Verify exact bit alignment on a non-uniform pattern with trailing zero words.
    BitSet pattern = new BitSet(200);
    for (int i = 0; i < 100; i++) {
      if (i % 3 == 0 || i % 7 == 1) {
        pattern.set(i);
      }
    }
    for (int from : fromOffsets) {
      for (int to = from; to <= 100; to++) {
        BitSet slice = pattern.get(from, to);
        int expectedCardinality = 0;
        int expectedLength = 0;
        for (int i = 0; i < to - from; i++) {
          boolean expected = pattern.get(from + i);
          if (expected != slice.get(i)) {
            fail("from=" + from + ", to=" + to + ", i=" + i + ": expected=" + expected);
          }
          if (expected) {
            expectedCardinality++;
            expectedLength = i + 1;
          }
        }
        assertEquals(expectedCardinality, slice.cardinality());
        assertEquals(expectedLength, slice.length());
        assertFalse(slice.get(to - from));
      }
    }

    // Check clamping when toIndex exceeds length() and ranges beyond length().
    BitSet tail = pattern.get(5, 1000);
    assertEquals(pattern.get(5, pattern.length()), tail);
    assertTrue(pattern.get(100, 1000).isEmpty());
    assertTrue(pattern.get(150, 200).isEmpty());

    // Check Integer.MAX_VALUE clamping.
    assertEquals(pattern, pattern.get(0, Integer.MAX_VALUE));
    assertEquals(pattern.get(5, pattern.length()), pattern.get(5, Integer.MAX_VALUE));
    assertTrue(pattern.get(Integer.MAX_VALUE, Integer.MAX_VALUE).isEmpty());

    // Check word-aligned fromIndex with toIndex > length().
    assertEquals(pattern, pattern.get(0, 1000));
    assertEquals(pattern.get(32, pattern.length()), pattern.get(32, 1000));
    assertEquals(pattern.get(64, pattern.length()), pattern.get(64, 1000));

    // Check exact-capacity boundary (last + 1 == array.length).
    BitSet exactWord = new BitSet();
    exactWord.set(31);
    BitSet exactSlice = exactWord.get(0, 32);
    assertEquals(exactWord, exactSlice);
    assertEquals(1, exactSlice.cardinality());
    assertTrue(exactSlice.get(31));

    // Check all-zero slices strictly below length().
    BitSet sparse = new BitSet();
    sparse.set(100);
    assertTrue(sparse.get(0, 64).isEmpty());
    assertTrue(sparse.get(5, 70).isEmpty());
  }
}
