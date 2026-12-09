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

import static java.util.Comparator.reverseOrder;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.AbstractCollection;
import java.util.AbstractList;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.ConcurrentModificationException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.RandomAccess;
import java.util.Set;
import java.util.Spliterator;
import java.util.Stack;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Vector;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

@SuppressWarnings({
  "CollectionIncompatibleType", // To test runtime behavior for incompatible types
  "nullness:toarray.nullable.elements.not.newarray" // Great warning. Bad when testing toArray.
})
public class CollectionsTest {

  @Test
  public void testArrayDeque() {
    ArrayDeque<String> deque = new ArrayDeque<>();
    assertEquals(0, deque.size());
    deque.add("a");
    assertEquals(1, deque.size());
    assertEquals("a", deque.peekFirst());
    assertEquals("a", deque.peekLast());

    deque.add("o");
    assertEquals(2, deque.size());

    assertEquals("a", deque.peekFirst());
    assertEquals("o", deque.peekLast());
    assertEquals("o", deque.pollLast());

    assertEquals(1, deque.size());

    assertEquals("a", deque.peekFirst());
    assertEquals("a", deque.peekLast());
    assertEquals("a", deque.removeFirst());

    assertEquals(0, deque.size());
  }

  @Test
  public void testArrayList_randomAccess() {
    List<String> list = new ArrayList<>();
    list.add("Hello");
    list.add("World");
    assertTrue(list instanceof RandomAccess);
    assertTrue(list.subList(1, 1) instanceof RandomAccess);
  }

  private static class RandomAccessAbstractList<E extends @Nullable Object> extends AbstractList<E>
      implements RandomAccess {
    private final ArrayList<E> backing;
    int removeRangeCalls = 0;

    RandomAccessAbstractList(Collection<? extends E> initial) {
      this.backing = new ArrayList<>(initial);
    }

    @Override
    public E get(int index) {
      return backing.get(index);
    }

    @Override
    public int size() {
      return backing.size();
    }

    @Override
    public E set(int index, E element) {
      return backing.set(index, element);
    }

    @Override
    public void add(int index, E element) {
      backing.add(index, element);
      modCount++;
    }

    @Override
    public E remove(int index) {
      E removed = backing.remove(index);
      modCount++;
      return removed;
    }

    @Override
    protected void removeRange(int fromIndex, int toIndex) {
      removeRangeCalls++;
      super.removeRange(fromIndex, toIndex);
    }
  }

  @SuppressWarnings("JdkImmutableCollections")
  @Test
  public void testSubList_randomAccess() {
    RandomAccessAbstractList<String> customRa =
        new RandomAccessAbstractList<>(Arrays.asList("a", "b", "c", "d", "e"));
    assertTrue(customRa instanceof RandomAccess);
    List<String> sub = customRa.subList(1, 4);
    assertTrue(sub instanceof RandomAccess);
    assertEquals(Arrays.asList("b", "c", "d"), sub);
    assertEquals(Arrays.asList("b", "c", "d").hashCode(), sub.hashCode());
    assertEquals("[b, c, d]", sub.toString());
    assertArrayEquals(new Object[] {"b", "c", "d"}, sub.toArray());

    List<String> nested = sub.subList(1, 3);
    assertTrue(nested instanceof RandomAccess);
    assertEquals(Arrays.asList("c", "d"), nested);

    assertEquals("c", nested.set(0, "C"));
    assertEquals("C", customRa.get(2));
    nested.add(1, "X");
    assertEquals(Arrays.asList("C", "X", "d"), nested);
    assertEquals(Arrays.asList("b", "C", "X", "d"), sub);
    assertEquals(Arrays.asList("a", "b", "C", "X", "d", "e"), customRa);
    assertEquals("X", nested.remove(1));
    assertEquals(Arrays.asList("b", "C", "d"), sub);
    nested.clear();
    assertEquals(1, customRa.removeRangeCalls);
    assertTrue(nested.isEmpty());
    assertEquals(Arrays.asList("b"), sub);
    assertEquals(Arrays.asList("a", "b", "e"), customRa);

    customRa.add("f");
    assertThrows(ConcurrentModificationException.class, () -> sub.get(0));
    assertThrows(ConcurrentModificationException.class, () -> sub.size());
    assertThrows(ConcurrentModificationException.class, () -> sub.iterator());
    assertThrows(ConcurrentModificationException.class, () -> sub.equals(Arrays.asList("b")));
    assertThrows(ConcurrentModificationException.class, () -> nested.size());
    assertThrows(ConcurrentModificationException.class, () -> nested.isEmpty());
    assertThrows(ConcurrentModificationException.class, () -> nested.iterator());
    assertThrows(ConcurrentModificationException.class, () -> nested.listIterator());
    assertThrows(
        ConcurrentModificationException.class, () -> nested.equals(Collections.emptyList()));
    assertThrows(
        ConcurrentModificationException.class, () -> nested.addAll(Collections.singletonList("z")));

    List<String> nonRaAbstract = new TestList<>("a");
    assertFalse(nonRaAbstract instanceof RandomAccess);
    assertFalse(nonRaAbstract.subList(0, 1) instanceof RandomAccess);

    List<String> linkedList = new LinkedList<>(Arrays.asList("a", "b", "c", "d"));
    assertFalse(linkedList instanceof RandomAccess);
    List<String> linkedSub = linkedList.subList(1, 3);
    assertFalse(linkedSub instanceof RandomAccess);
    assertFalse(linkedSub.subList(0, 1) instanceof RandomAccess);
    assertEquals(Arrays.asList("b", "c"), linkedSub);
    assertEquals("b", linkedSub.set(0, "B"));
    linkedSub.add("X");
    assertEquals(Arrays.asList("a", "B", "c", "X", "d"), linkedList);
    linkedSub.clear();
    assertEquals(Arrays.asList("a", "d"), linkedList);

    List<String> unmodifiableRa = Collections.unmodifiableList(Arrays.asList("a", "b", "c"));
    assertTrue(unmodifiableRa instanceof RandomAccess);
    List<String> unmodifiableRaSub = unmodifiableRa.subList(0, 2);
    assertTrue(unmodifiableRaSub instanceof RandomAccess);
    assertTrue(unmodifiableRaSub.subList(0, 1) instanceof RandomAccess);
    assertEquals(Arrays.asList("a", "b"), unmodifiableRaSub);
    assertThrows(UnsupportedOperationException.class, () -> unmodifiableRaSub.set(0, "x"));

    List<String> unmodifiableArrayList =
        Collections.unmodifiableList(new ArrayList<>(Arrays.asList("a", "b", "c")));
    assertTrue(unmodifiableArrayList.subList(0, 2) instanceof RandomAccess);

    List<String> unmodifiableLinked = Collections.unmodifiableList(linkedList);
    assertFalse(unmodifiableLinked instanceof RandomAccess);
    assertFalse(unmodifiableLinked.subList(0, 2) instanceof RandomAccess);

    List<String> empty = Collections.emptyList();
    assertTrue(empty instanceof RandomAccess);
    assertTrue(empty.subList(0, 0) instanceof RandomAccess);

    List<String> singleton = Collections.singletonList("a");
    assertTrue(singleton instanceof RandomAccess);
    assertTrue(singleton.subList(0, 1) instanceof RandomAccess);
    assertTrue(singleton.subList(0, 0) instanceof RandomAccess);

    List<String> copies = Collections.nCopies(3, "a");
    assertTrue(copies instanceof RandomAccess);
    assertTrue(copies.subList(0, 2) instanceof RandomAccess);

    List<String> emptyOf = List.of();
    assertTrue(emptyOf instanceof RandomAccess);
    assertTrue(emptyOf.subList(0, 0) instanceof RandomAccess);

    List<String> listOf = List.of("a", "b", "c");
    assertTrue(listOf instanceof RandomAccess);
    assertTrue(listOf.subList(0, 2) instanceof RandomAccess);
    assertTrue(listOf.subList(0, 2).subList(0, 1) instanceof RandomAccess);

    List<String> copyOf = List.copyOf(Arrays.asList("a", "b", "c"));
    assertTrue(copyOf instanceof RandomAccess);
    assertTrue(copyOf.subList(0, 2) instanceof RandomAccess);
  }

  static class AddCountList<T> extends ArrayList<T> {
    int addCount = 0;

    AddCountList() {}

    @Override
    public boolean add(T item) {
      addCount++;
      return super.add(item);
    }

    @Override
    public boolean addAll(Collection<? extends T> c) {
      return super.addAll(c);
    }

    @Override
    public boolean contains(@Nullable Object o) {
      return super.contains(o);
    }

    @Override
    public boolean containsAll(Collection<?> c) {
      return super.containsAll(c);
    }

    @Override
    public boolean remove(@Nullable Object o) {
      return super.remove(o);
    }

    @Override
    public boolean removeAll(Collection<?> c) {
      return super.removeAll(c);
    }

    @Override
    public boolean retainAll(Collection<?> c) {
      return super.retainAll(c);
    }
  }

  @Test
  public void testJavaListSignatures() {
    ArrayList<String> arrayList = new ArrayList<>();
    AbstractList<String> abstractList = arrayList; // Verify assignability to AbstractList
    arrayList.add("Hello");
    assertEquals(1, arrayList.size());
    assertEquals("Hello", arrayList.get(0));

    AddCountList<String> addCountList = new AddCountList<>();
    assertEquals(0, addCountList.addCount);
    addCountList.add("Hello");
    assertEquals(1, addCountList.addCount);
  }

  @Test
  @SuppressWarnings("argument.type.incompatible") // for `null` in `getOrDefault(..., null)`
  public void testJavaMapSignatures() {
    // Map and HashMap are mapped to separate native types, we test bridged methods with each type
    // as the target because they are dispatched statically.
    HashMap<String, Integer> hashMap = new HashMap<>();
    AbstractMap<String, Integer> abstractMap = hashMap; // Checking the class hierarchy
    Map<String, Integer> map = hashMap;
    map.put("a", 1);
    hashMap.put("b", 2);

    assertEquals((Object) 1, map.get("a"));
    assertEquals((Object) 1, hashMap.get("a"));
    assertEquals((Object) 2, map.get((Object) "b"));
    assertEquals((Object) 2, hashMap.get((Object) "b"));
    assertEquals(null, map.get("c"));
    assertEquals(null, hashMap.get("c"));
    assertEquals(null, map.get(new Object()));
    assertEquals(null, hashMap.get(new Object()));

    assertEquals((Object) 1, map.getOrDefault("a", 1));
    assertEquals((Object) 1, hashMap.getOrDefault("a", 1));
    assertEquals((Object) 2, map.getOrDefault((Object) "b", 2));
    assertEquals((Object) 2, hashMap.getOrDefault((Object) "b", 2));
    assertEquals((Object) 3, map.getOrDefault("c", 3));
    assertEquals((Object) 3, hashMap.getOrDefault("c", 3));
    assertEquals((Object) 3, map.getOrDefault(new Object(), 3));
    assertEquals((Object) 3, hashMap.getOrDefault(new Object(), 3));
    assertNull(map.getOrDefault("c", null));
    assertNull(hashMap.getOrDefault("c", null));
    assertNull(map.getOrDefault(new Object(), null));
    assertNull(hashMap.getOrDefault(new Object(), null));

    assertTrue(map.containsKey("b"));
    assertTrue(hashMap.containsKey("b"));
    assertTrue(map.containsKey((Object) "a"));
    assertTrue(hashMap.containsKey((Object) "a"));
    assertFalse(map.containsKey("c"));
    assertFalse(hashMap.containsKey("c"));
    assertFalse(map.containsKey(new Object()));
    assertFalse(hashMap.containsKey(new Object()));

    assertTrue(map.containsValue(1));
    assertTrue(hashMap.containsValue(1));
    assertTrue(map.containsValue((Object) 2));
    assertTrue(hashMap.containsValue((Object) 2));
    assertFalse(map.containsValue(3));
    assertFalse(hashMap.containsValue(3));
    assertFalse(map.containsValue(new Object()));
    assertFalse(hashMap.containsValue(new Object()));
  }

  @Test
  public void testJavaMapSignatures_stateful() {
    // Map and HashMap are mapped to separate native types, we test bridged methods with each type
    // as the target because they are dispatched statically.
    HashMap<String, Integer> hashMap = new HashMap<>();
    Map<String, Integer> map = hashMap;

    // put/putIfAbsent
    assertNull("put should return null for new values", map.put("a", 1));
    assertEquals("put should return old value", (Object) 1, map.put("a", 2));
    assertNull("putIfAbsent should return null for new values", map.putIfAbsent("b", 1));
    assertEquals("putIfAbsent should return current value", (Object) 1, map.putIfAbsent("b", 2));
    assertEquals("putIfAbsent shouldn't override", (Object) 1, map.get("b"));

    // replace/replaceAll
    assertEquals("replacement should return old value", (Object) 2, map.replace("a", 3));
    assertNull("replacement should fail", map.replace("c", 1));
    assertNull("replace should add nothing", map.get("c"));
    assertTrue("replacement should succeed", map.replace("a", 3, 4));
    assertFalse("replacement should fail", map.replace("a", 3, 5));
    assertEquals("replace should override", (Object) 4, map.get("a"));
    map.replaceAll((k, v) -> 6);
    assertEquals("Post replace all map size", 2, map.size());
    assertEquals("Post replace all key:A", (Object) 6, map.get("a"));
    assertEquals("Post replace all key:B", (Object) 6, map.get("b"));

    // remove
    assertNull("removal should fail", map.remove(new Object()));
    assertEquals("removal should succeed", (Object) 6, map.remove("a"));
    assertEquals("removal should remove", 1, map.size());
    assertFalse("targeted removal should fail if mismatch", map.remove((Object) "b", 5));
    assertEquals("failed removal shouldn't affect size", 1, map.size());
    assertTrue("targeted removal should succeed", map.remove((Object) "b", 6));
    assertEquals("targeted removal should remove", 0, map.size());
  }

  @Test
  public void testJavaHashMapSignatures_stateful() {
    // Map and HashMap are mapped to separate native types, we test bridged methods with each type
    // as the target because they are dispatched statically.
    HashMap<String, Integer> map = new HashMap<>();

    // put/putIfAbsent
    assertNull("put should return null for new values", map.put("a", 1));
    assertEquals("put should return old value", (Object) 1, map.put("a", 2));
    assertNull("putIfAbsent should return null for new values", map.putIfAbsent("b", 1));
    assertEquals("putIfAbsent should return current value", (Object) 1, map.putIfAbsent("b", 2));
    assertEquals("putIfAbsent shouldn't override", (Object) 1, map.get("b"));

    // replace/replaceAll
    assertEquals("replacement should return old value", (Object) 2, map.replace("a", 3));
    assertNull("replacement should fail", map.replace("c", 1));
    assertNull("replace should add nothing", map.get("c"));
    assertTrue("replacement should succeed", map.replace("a", 3, 4));
    assertFalse("replacement should fail", map.replace("a", 3, 5));
    assertEquals("replace should override", (Object) 4, map.get("a"));
    map.replaceAll((k, v) -> 6);
    assertEquals("Post replace all map size", 2, map.size());
    assertEquals("Post replace all key:A", (Object) 6, map.get("a"));
    assertEquals("Post replace all key:B", (Object) 6, map.get("b"));

    // remove
    assertNull("removal should fail", map.remove(new Object()));
    assertEquals("removal should succeed", (Object) 6, map.remove("a"));
    assertEquals("removal should remove", 1, map.size());
    assertFalse("targeted removal should fail if mismatch", map.remove((Object) "b", 5));
    assertEquals("failed removal shouldn't affect size", 1, map.size());
    assertTrue("targeted removal should succeed", map.remove((Object) "b", 6));
    assertEquals("targeted removal should remove", 0, map.size());
  }

  @Test
  public void testMapMerge() {
    // TODO(b/275568112): value is nullable so we can test a remapper function that returns null.
    Map<String, @Nullable Integer> map = new HashMap<>();
    BiFunction<@Nullable Integer, @Nullable Integer, @Nullable Integer> adder =
        (a, b) -> {
          if (a == null || b == null) {
            return 0;
          }
          return a + b;
        };

    map.merge("a", 1, adder);
    map.merge("b", 1, adder);
    map.merge("a", 2, adder);
    map.merge("a", 3, adder);

    assertEquals(2, map.size());
    assertEquals(Integer.valueOf(1 + 2 + 3), map.get("a"));
    assertEquals(Integer.valueOf(1), map.get("b"));

    BiFunction<@Nullable Integer, @Nullable Integer, @Nullable Integer> returnNull = (a, b) -> null;
    map.merge("a", 42, returnNull);
    assertEquals(1, map.size());
  }

  private static class TestMap<K extends @Nullable Object, V extends @Nullable Object>
      extends AbstractMap<K, V> implements Map<K, V> {

    private final Set<Entry<K, V>> entrySet = new HashSet<>();

    public int getCalls = 0;
    public int containsKeyCalls = 0;
    public int containsValueCalls = 0;
    public int removeCalls = 0;

    @Override
    public Set<Entry<K, V>> entrySet() {
      return entrySet;
    }

    @Override
    public @Nullable V get(@Nullable Object key) {
      getCalls++;
      return super.get(key);
    }

    @Override
    public boolean containsKey(@Nullable Object key) {
      containsKeyCalls++;
      return super.containsKey(key);
    }

    @Override
    public boolean containsValue(@Nullable Object value) {
      containsValueCalls++;
      return super.containsValue(value);
    }

    @Override
    public @Nullable V remove(@Nullable Object key) {
      removeCalls++;
      return super.remove(key);
    }

    // The following overrides are only there to check that the override (with the Java signatures
    // of the method) compiles.
    @Override
    @SuppressWarnings("nullness:override") // Checker expects @PolyNull (missing in JSpecify)
    public @Nullable V compute(
        K key,
        BiFunction<? super K, ? super @Nullable V, ? extends @Nullable V> remappingFunction) {
      return super.compute(key, remappingFunction);
    }

    @Override
    @SuppressWarnings({
      "nullness:override",
      "nullness:return"
    }) // Checker expects @PolyNull (missing in JSpecify)
    public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
      return super.computeIfAbsent(key, mappingFunction);
    }

    @Override
    @SuppressWarnings("nullness:override") // Checker expects @PolyNull (missing in JSpecify)
    public @Nullable V computeIfPresent(
        K key, BiFunction<? super K, ? super @NonNull V, ? extends @Nullable V> remappingFunction) {
      return super.computeIfPresent(key, remappingFunction);
    }

    @Override
    public void forEach(BiConsumer<? super K, ? super V> action) {
      super.forEach(action);
    }

    @Override
    // Checker framework uses V, JSpecify uses @Nullable V
    @SuppressWarnings({"nullness:override", "nullness:argument.type"})
    public @Nullable V getOrDefault(@Nullable Object key, @Nullable V defaultValue) {
      return super.getOrDefault(key, defaultValue);
    }

    @Override
    // Checker framework uses @PolyNull V, JSpecify uses @Nullable V
    @SuppressWarnings({"nullness:override", "argument.type"})
    public @Nullable V merge(
        K key,
        @NonNull V value,
        BiFunction<? super @NonNull V, ? super @NonNull V, ? extends @Nullable V> remap) {
      return super.merge(key, value, remap);
    }

    @Override
    public void putAll(Map<? extends K, ? extends V> m) {
      super.putAll(m);
    }

    @Override
    public @Nullable V putIfAbsent(K key, V value) {
      return super.putIfAbsent(key, value);
    }

    @Override
    public boolean remove(@Nullable Object key, @Nullable Object value) {
      return super.remove(key, value);
    }

    @Override
    public @Nullable V replace(K key, V value) {
      return super.replace(key, value);
    }

    @Override
    public boolean replace(K key, V oldValue, V newValue) {
      return super.replace(key, oldValue, newValue);
    }

    @Override
    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
      super.replaceAll(function);
    }
  }

  @Test
  public void testAbstractMapSubclass_bridgedOverridesAreCalled() {
    TestMap<Integer, String> testMap = new TestMap<>();
    Map<Integer, String> map = testMap; // This will be typed as plain MutableMap in Kotlin output

    assertEquals(null, map.get(1));
    assertEquals(1, testMap.getCalls);

    assertEquals(null, map.get((Object) 2));
    assertEquals(2, testMap.getCalls);

    assertEquals(false, map.containsKey(3));
    assertEquals(1, testMap.containsKeyCalls);

    assertEquals(false, map.containsKey((Object) 4));
    assertEquals(2, testMap.containsKeyCalls);

    assertEquals(false, map.containsValue(5));
    assertEquals(1, testMap.containsValueCalls);

    assertEquals(false, map.containsValue((Object) 6));
    assertEquals(2, testMap.containsValueCalls);

    assertEquals(null, map.remove(7));
    assertEquals(1, testMap.removeCalls);

    assertEquals(null, map.remove((Object) 8));
    assertEquals(2, testMap.removeCalls);
  }

  @Test
  public void testToArrayNativeList() {
    Collection<String> stringCollection = Arrays.asList("Hello", "World");
    String[] stringArray1 = new String[] {""};
    String[] stringArray2 = new String[] {"", ""};
    @Nullable String[] stringArray3 = new @Nullable String[3];

    Object[] toArrayResult = stringCollection.toArray();
    assertArrayEquals(new Object[] {"Hello", "World"}, toArrayResult);
    assertEquals(Object[].class, toArrayResult.getClass());

    @Nullable String[] toStringArrayResult = stringCollection.toArray(stringArray1);
    assertTrue(toStringArrayResult != stringArray1);
    assertArrayEquals(new String[] {"Hello", "World"}, toStringArrayResult);
    assertEquals(stringArray1.getClass(), toStringArrayResult.getClass());

    assertTrue(stringArray2 == stringCollection.toArray(stringArray2));
    assertArrayEquals(new String[] {"Hello", "World"}, stringArray2);

    stringArray3[2] = "unmodified"; // We expect this to get nulled by toArray.
    assertTrue(stringArray3 == stringCollection.toArray(stringArray3));
    assertArrayEquals(new @Nullable String[] {"Hello", "World", null}, stringArray3);
  }

  private static class TestList<E extends @Nullable Object> extends AbstractList<E>
      implements List<E> {

    private final E theElement;
    public int parallelStreamCalls = 0;
    public int streamCalls = 0;
    public int toArrayCalls = 0;
    public int toArrayTypedCalls = 0;
    public int getFirstCalls = 0;
    public int getLastCalls = 0;

    public TestList(E theElement) {
      this.theElement = theElement;
    }

    @Override
    public E get(int index) {
      return theElement;
    }

    @Override
    public int size() {
      return 1;
    }

    // The following overrides are only there to check that the override (with the Java signatures
    // of the method) compiles.
    @Override
    public boolean addAll(Collection<? extends E> c) {
      return super.addAll(c);
    }

    @Override
    public boolean addAll(int index, Collection<? extends E> c) {
      return super.addAll(index, c);
    }

    @Override
    public boolean contains(@Nullable Object o) {
      return super.contains(o);
    }

    @Override
    public boolean containsAll(Collection<? extends @Nullable Object> c) {
      return super.containsAll(c);
    }

    @Override
    public int indexOf(@Nullable Object o) {
      return super.indexOf(o);
    }

    @Override
    public int lastIndexOf(@Nullable Object o) {
      return super.lastIndexOf(o);
    }

    @Override
    public Stream<E> parallelStream() {
      parallelStreamCalls++;
      return super.parallelStream();
    }

    @Override
    public boolean remove(@Nullable Object o) {
      return super.remove(o);
    }

    @Override
    public boolean removeAll(Collection<? extends @Nullable Object> c) {
      return super.removeAll(c);
    }

    @Override
    public boolean removeIf(Predicate<? super E> filter) {
      return super.removeIf(filter);
    }

    @Override
    public void replaceAll(UnaryOperator<E> operator) {
      super.replaceAll(operator);
    }

    @Override
    public boolean retainAll(Collection<? extends @Nullable Object> c) {
      return super.retainAll(c);
    }

    @Override
    public Spliterator<E> spliterator() {
      return super.spliterator();
    }

    @Override
    public Stream<E> stream() {
      streamCalls++;
      return super.stream();
    }

    @Override
    @SuppressWarnings("nullness:override.return") // Checker/JSpecify differences.
    public @Nullable Object[] toArray() {
      toArrayCalls++;
      int savedToArrayTypedCalls = toArrayTypedCalls;
      try {
        return super.toArray();
      } finally {
        // Restore number of toArray(T[] a) calls, to ignore potential calls from super.toArray().
        toArrayTypedCalls = savedToArrayTypedCalls;
      }
    }

    @Override
    // Checker/JSpecify differences.
    @SuppressWarnings({"nullness:return.type", "nullness:override.param"})
    public <T extends @Nullable Object> T[] toArray(T[] a) {
      toArrayTypedCalls++;
      return super.toArray(a);
    }

    @Override
    public E getFirst() {
      getFirstCalls++;
      return super.getFirst();
    }

    @Override
    public E getLast() {
      getLastCalls++;
      return super.getLast();
    }
  }

  @Test
  public void testCustomList_streamDefaultImpls() {
    TestList<String> testList = new TestList<>("test");
    // Regression test. The default implementations used to recurse infinitely.
    Stream<String> stream = testList.stream();
    assertEquals(1, testList.streamCalls);
    Stream<String> parallelStream = testList.parallelStream();
    assertEquals(1, testList.parallelStreamCalls);

    List<String> list = testList;
    // Trampoline call on Kotlin Native. Regular virtual call on JVM
    stream = list.stream();
    assertEquals(2, testList.streamCalls);
    parallelStream = list.parallelStream();
    assertEquals(2, testList.parallelStreamCalls);
  }

  @Test
  public void testListGetFirstLast() {
    List<String> list = new ArrayList<>();
    list.add("first");
    list.add("middle");
    list.add("last");

    assertEquals("first", list.getFirst());
    assertEquals("last", list.getLast());
  }

  @Test
  public void testListGetFirstLast_empty() {
    List<String> list = new ArrayList<>();
    assertThrows(NoSuchElementException.class, () -> list.getFirst());
    assertThrows(NoSuchElementException.class, () -> list.getLast());
  }

  @Test
  public void testCustomList_getFirstLastOverridesAreCalled() {
    TestList<String> testList = new TestList<>("only");
    List<String> list = testList;

    assertEquals("only", list.getFirst());
    assertEquals(1, testList.getFirstCalls);

    assertEquals("only", list.getLast());
    assertEquals(1, testList.getLastCalls);
  }

  @Test
  public void testRemoveIf() {
    ArrayList<String> list = new ArrayList<>();
    list.add("A");
    list.add("B");
    assertFalse(list.removeIf(e -> e.equals("C")));
    assertEquals(2, list.size());

    assertTrue(list.removeIf(e -> e.equals("A")));
    assertEquals(1, list.size());
  }

  @Test
  public void testStack() {
    Stack<String> stack = new Stack<>();
    assertEquals(0, stack.size());
    stack.push("A");
    assertEquals(1, stack.size());
    stack.push("B");
    assertEquals(2, stack.size());

    assertEquals("B", stack.peek());
    assertEquals(2, stack.size());
    assertEquals("B", stack.pop());
    assertEquals(1, stack.size());

    assertEquals("A", stack.peek());
    assertEquals(1, stack.size());
    assertEquals("A", stack.pop());
    assertEquals(0, stack.size());
  }

  @Test
  public void testToArrayPolymorphism() {
    TestList<String> testList = new TestList<>("content");

    @Nullable Object[] untypedResult = testList.toArray();
    assertEquals(Object[].class, untypedResult.getClass());
    assertTrue(Arrays.equals(new Object[] {"content"}, untypedResult));
    assertEquals(1, testList.toArrayCalls);

    String[] typedResult = testList.toArray(new String[0]);
    assertEquals(1, testList.toArrayTypedCalls);
    // Note: new String[0].getClass() on JVM will result in String[].class on Kotlin JVM at runtime.
    // Whereas String[].class would result in Object[].class (there is no Kotlin syntax for
    // String[].class).
    assertEquals(new String[0].getClass(), typedResult.getClass());
    assertTrue(Arrays.equals(new String[] {"content"}, typedResult));
  }

  @Test
  public void testVector() {
    Vector<String> list = new Vector<>();
    list.add("A");
    list.add("B");
    assertFalse(list.removeIf(e -> e.equals("C")));
    assertEquals(2, list.size());

    assertTrue(list.removeIf(e -> e.equals("A")));
    assertEquals(1, list.size());
  }

  @Test
  public void testListSort() {
    List<Integer> list = new ArrayList<>();
    list.add(1);
    list.add(4);
    list.add(2);
    list.add(3);
    list.sort(null);
    assertEquals(new Integer[] {1, 2, 3, 4}, list.toArray());
  }

  @Test
  public void testListSortComparator() {
    List<Integer> list = new ArrayList<>();
    list.add(1);
    list.add(4);
    list.add(2);
    list.add(3);
    list.sort(reverseOrder());
    assertEquals(new Integer[] {4, 3, 2, 1}, list.toArray());
  }

  enum Fruit {
    APPLE,
    ORANGE
  }

  @Test
  public void testEnumSet() {
    EnumSet<Fruit> enumSet = EnumSet.of(Fruit.APPLE);
    assertTrue(enumSet.contains(Fruit.APPLE));
    assertFalse(enumSet.contains(Fruit.ORANGE));
  }

  @Test
  public void testEnumSet_allOf() {
    EnumSet<Fruit> enumSet = EnumSet.allOf(Fruit.class);
    assertEquals(2, enumSet.size());
    assertTrue(enumSet.contains(Fruit.APPLE));
    assertTrue(enumSet.contains(Fruit.ORANGE));
    assertArrayEquals(new Fruit[] {Fruit.APPLE, Fruit.ORANGE}, enumSet.toArray());
  }

  @Test
  public void testEnumSet_noneOf() {
    EnumSet<Fruit> enumSet = EnumSet.noneOf(Fruit.class);
    assertTrue(enumSet.isEmpty());
    assertTrue(enumSet.add(Fruit.ORANGE));
    assertFalse(enumSet.add(Fruit.ORANGE));
    assertEquals(1, enumSet.size());
  }

  @Test
  public void testEnumSet_copyOf() {
    EnumSet<Fruit> enumSet = EnumSet.copyOf(EnumSet.of(Fruit.ORANGE, Fruit.APPLE));
    assertArrayEquals(new Fruit[] {Fruit.APPLE, Fruit.ORANGE}, enumSet.toArray());
    assertEquals(enumSet, enumSet.clone());
  }

  @Test
  public void testEnumMap() {
    EnumMap<Fruit, String> enumMap = new EnumMap<>(Fruit.class);
    enumMap.put(Fruit.APPLE, "apple");
    assertEquals("apple", enumMap.get(Fruit.APPLE));
    assertEquals(enumMap.get(Fruit.ORANGE), null);
  }

  @Test
  public void testTreeMap() {
    NavigableMap<String, String> map = new TreeMap<>();
    map.put("foo", "1");
    map.put("bar", "2");
    map.put("baz", "3");
    assertEquals("1", map.get("foo"));
    assertEquals(new String[] {"bar", "baz", "foo"}, map.keySet().toArray());
  }

  @Test
  public void testTreeSet() {
    NavigableSet<Integer> set = new TreeSet<>();
    set.add(3);
    set.add(1);
    set.add(4);
    set.add(1);
    set.add(5);
    assertEquals(new Integer[] {1, 3, 4, 5}, set.toArray());
  }

  @Test
  public void testIterator_customForEachRemaining() {
    CustomIterator customIterator = new CustomIterator();
    Iterator<Integer> iterator = customIterator;

    iterator.forEachRemaining(element -> {});

    assertTrue(customIterator.didCallForEachRemaining);
  }

  @Test
  public void testIterable_customForEach() {
    CustomIterable customIterable = new CustomIterable();
    Iterable<Integer> iterable = customIterable;

    iterable.forEach(element -> {});

    assertTrue(customIterable.didCallForEach);
  }

  static class CustomIterator implements Iterator<Integer> {
    boolean didCallForEachRemaining = false;

    @Override
    public boolean hasNext() {
      return false;
    }

    @Override
    public Integer next() {
      throw new UnsupportedOperationException();
    }

    @Override
    public void forEachRemaining(Consumer<? super Integer> action) {
      didCallForEachRemaining = true;
      Iterator.super.forEachRemaining(action);
    }
  }

  static class CustomIterable implements Iterable<Integer> {
    boolean didCallForEach = false;

    @Override
    public Iterator<Integer> iterator() {
      return new CustomIterator();
    }

    @Override
    public void forEach(Consumer<? super Integer> action) {
      didCallForEach = true;
      Iterable.super.forEach(action);
    }
  }

  private static class IdentityHashMapTestObject {
    private final int i;

    IdentityHashMapTestObject(int i) {
      this.i = i;
    }

    @Override
    public boolean equals(@Nullable Object that) {
      if (that == null || !(that instanceof IdentityHashMapTestObject)) {
        return false;
      }

      return this.i == ((IdentityHashMapTestObject) that).i;
    }

    @Override
    public int hashCode() {
      return Integer.hashCode(i);
    }
  }

  @Test
  public void testIdentityHashMap() {
    IdentityHashMap<IdentityHashMapTestObject, String> identityHashMap = new IdentityHashMap<>();
    IdentityHashMapTestObject i1 = new IdentityHashMapTestObject(1);
    IdentityHashMapTestObject i1Prime = new IdentityHashMapTestObject(1);
    IdentityHashMapTestObject i2 = new IdentityHashMapTestObject(2);
    IdentityHashMapTestObject i3 = new IdentityHashMapTestObject(3);

    identityHashMap.put(i1, "a");
    identityHashMap.put(i1Prime, "b");
    identityHashMap.put(i2, "c");
    identityHashMap.put(i1, "e");

    assertEquals(3, identityHashMap.size());
    assertEquals("e", identityHashMap.get(i1));
    assertEquals("b", identityHashMap.get(i1Prime));
    assertEquals("c", identityHashMap.get(i2));
    assertNull(identityHashMap.get(new IdentityHashMapTestObject(1)));
  }

  @Test
  public void testSingleton_throwsOnHashCode() {
    Object o =
        new Object() {
          @Override
          public int hashCode() {
            throw new RuntimeException("hashCode throws");
          }
        };
    Set<Object> unused = Collections.singleton(o);
  }

  @Test
  public void testSingletonMap_throwsOnHashCode() {
    Object k =
        new Object() {
          @Override
          public int hashCode() {
            throw new RuntimeException("hashCode throws");
          }
        };
    Map<Object, String> unused = Collections.singletonMap(k, "value");
  }

  static class EmptyIterator<E extends @Nullable Object> implements Iterator<E> {
    @Override
    public boolean hasNext() {
      return false;
    }

    @Override
    public E next() {
      throw new NoSuchElementException();
    }
  }

  static class EmptyCollection<E extends @Nullable Object> extends AbstractCollection<E>
      implements Collection<E> {
    @Override
    public int size() {
      return 0;
    }

    @Override
    public Iterator<E> iterator() {
      return new EmptyIterator<>();
    }
  }

  static class EmptySet<E extends @Nullable Object> extends AbstractSet<E> implements Set<E> {
    @Override
    public Iterator<E> iterator() {
      return new EmptyIterator<>();
    }

    @Override
    public int size() {
      return 0;
    }
  }

  static class EmptyList<E extends @Nullable Object> extends AbstractList<E> implements List<E> {
    @Override
    public E get(int index) {
      throw new IndexOutOfBoundsException();
    }

    @Override
    public int size() {
      return 0;
    }
  }

  static class EmptyMap<K extends @Nullable Object, V extends @Nullable Object>
      extends AbstractMap<K, V> implements Map<K, V> {
    @Override
    public Set<Entry<K, V>> entrySet() {
      return new EmptySet<>();
    }
  }

  @SuppressWarnings("nullness")
  @Test
  public void testMapEntry() {
    Map.Entry<String, String> entry = Map.entry("hello", "world");
    assertEquals("hello", entry.getKey());
    assertEquals("world", entry.getValue());
    assertThrows(UnsupportedOperationException.class, () -> entry.setValue("new world"));

    assertThrows(NullPointerException.class, () -> Map.entry(null, "world"));
    assertThrows(NullPointerException.class, () -> Map.entry("hello", null));
  }

  @Test
  public void testPriorityQueue_equalElementsNotSwapped() {
    Comparator<String> byFirstChar = Comparator.comparingInt(s -> s.charAt(0));

    // 1. addAll with 2 equal-priority elements preserves order and matches offer().
    PriorityQueue<String> addAllQueue = new PriorityQueue<>(byFirstChar);
    addAllQueue.addAll(Arrays.asList("a1", "a2"));

    PriorityQueue<String> offerQueue = new PriorityQueue<>(byFirstChar);
    offerQueue.offer("a1");
    offerQueue.offer("a2");

    assertEquals("a1", addAllQueue.poll());
    assertEquals("a2", addAllQueue.poll());
    assertEquals("a1", offerQueue.poll());
    assertEquals("a2", offerQueue.poll());

    // 2. addAll with 3 equal-priority elements keeps the first element at root during makeHeap.
    PriorityQueue<String> threeEqualQueue = new PriorityQueue<>(byFirstChar);
    threeEqualQueue.addAll(Arrays.asList("a1", "a2", "a3"));
    assertEquals("a1", threeEqualQueue.peek());

    // 3. Sift-down during poll() does not needlessly swap equal elements down the tree.
    // Build heap: index 0="a1", index 1="b1", index 2="c1", index 3="b2", index 4="b3".
    PriorityQueue<String> pollSiftDownQueue = new PriorityQueue<>(byFirstChar);
    for (String item : Arrays.asList("a1", "b1", "c1", "b2", "b3")) {
      pollSiftDownQueue.offer(item);
    }
    // Removing "a1" moves the last element ("b3") to index 0. Because compare("b3", "b1") == 0,
    // mergeHeaps(0) should stop immediately without swapping "b3" with "b1" or "b2".
    assertEquals("a1", pollSiftDownQueue.poll());
    assertEquals("b3", pollSiftDownQueue.peek());

    // 4. Draining mixed priorities with ties preserves valid non-decreasing priority order.
    PriorityQueue<String> mixedQueue = new PriorityQueue<>(byFirstChar);
    mixedQueue.addAll(Arrays.asList("c1", "a1", "b1", "a2", "c2", "b2"));
    assertEquals('a', Objects.requireNonNull(mixedQueue.poll()).charAt(0));
    assertEquals('a', Objects.requireNonNull(mixedQueue.poll()).charAt(0));
    assertEquals('b', Objects.requireNonNull(mixedQueue.poll()).charAt(0));
    assertEquals('b', Objects.requireNonNull(mixedQueue.poll()).charAt(0));
    assertEquals('c', Objects.requireNonNull(mixedQueue.poll()).charAt(0));
    assertEquals('c', Objects.requireNonNull(mixedQueue.poll()).charAt(0));
    assertTrue(mixedQueue.isEmpty());
  }
}
